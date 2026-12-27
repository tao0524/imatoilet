package com.imatoilet.backend;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 自治体用の取り込みの口を、Spring Boot・Jackson・Hibernate・H2 で確かめる試験。
 * 既存の ExternalToiletImportApiTest と同じ test プロファイル・同じトークンを使う。
 * 期限の巻き戻しを本物のトランザクションで確かめるため、このクラスには @Transactional を付けない（後片付けは自分でする）。
 * H2 では advisory lock を取らない（PostgreSQL のときだけ取る）。ロックの試験は PostgreSQL の試験で行う。
 */
@SpringBootTest(properties = "imatoilet.municipal-import.allow-test-ids=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(MunicipalImportApiTest.ClockConfig.class)
class MunicipalImportApiTest {
    private static final String URL = "/api/admin/toilets/import-municipal";
    private static final String LOOKUP = "/api/admin/toilets/import-municipal/lookup";
    private static final String TOKEN = "test-admin-token";
    private static final Instant NOW = Instant.parse("2026-12-22T00:00:00Z");
    static final StepClock CLOCK = new StepClock();

    /** instant() を呼ばれた回数を数え、決めた回から先は1時間後を返す時計。 */
    static class StepClock extends Clock {
        final AtomicInteger calls = new AtomicInteger();
        volatile int jumpAtCall = 0;
        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() {
            int n = calls.incrementAndGet();
            return (jumpAtCall > 0 && n >= jumpAtCall) ? NOW.plusSeconds(3600) : NOW;
        }
        void reset(int jump) { calls.set(0); jumpAtCall = jump; }
    }

    @TestConfiguration
    static class ClockConfig {
        @Bean @Primary
        Clock municipalImportTestClock() { return CLOCK; }
    }

    @Autowired MockMvc mockMvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired ToiletRepository toiletRepository;
    @Autowired EquipmentRepository equipmentRepository;

    @BeforeEach
    void setUp() { CLOCK.reset(0); toiletRepository.deleteAll(); }

    @AfterEach
    void tearDown() { toiletRepository.deleteAll(); }

    // ------------------------------------------------------------------ 組み立て
    static String sha(String body) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(body.getBytes(StandardCharsets.UTF_8)));
    }

    static String item(String id12, double lat, double lng, String extra) {
        return "{\"name\":\"試験トイレ" + id12 + "\",\"lat\":" + lat + ",\"lng\":" + lng
                + ",\"address\":\"岐阜県高山市試験町1\",\"source\":\"高山市（岐阜県オープンデータカタログ経由）\""
                + ",\"sourceUrl\":\"https://gifu-opendata.pref.gifu.lg.jp/dataset/c212032-016\""
                + ",\"sourceKey\":\"gifu_opendata\",\"sourceExternalId\":\"FAKE-TEST-212032-" + id12 + "\""
                + (extra.isEmpty() ? "" : "," + extra) + "}";
    }

    static String request(boolean dryRun, String notAfter, String... items) {
        return "{\"municipalityCode\":\"212032\",\"expectedCount\":" + items.length + ",\"dryRun\":" + dryRun
                + ",\"notAfter\":\"" + notAfter + "\",\"toilets\":[" + String.join(",", items) + "]}";
    }

    static String okDeadline() { return NOW.plusSeconds(600).toString(); }

    ResultActions send(String body, String token, String shaHeader) throws Exception {
        var b = post(URL).contentType(MediaType.APPLICATION_JSON).content(body.getBytes(StandardCharsets.UTF_8));
        if (token != null) b.header("X-Admin-Token", token);
        if (shaHeader != null) b.header("X-Payload-Sha256", shaHeader);
        return mockMvc.perform(b);
    }

    ResultActions send(String body) throws Exception { return send(body, TOKEN, sha(body)); }

    // ------------------------------------------------------------------ A：認証（R3 AdminTokenFilter L33〜34・L54〜55）
    @Test
    void a01_importWithoutOrWithWrongTokenIs401AndSavesNothing() throws Exception {
        String body = request(false, okDeadline(), item("000000000001", 36.1, 137.2, ""));
        send(body, null, sha(body)).andExpect(status().isUnauthorized());
        send(body, "wrong-token", sha(body)).andExpect(status().isUnauthorized());
        assertThat(toiletRepository.count()).isZero();
    }

    @Test
    void a02_lookupRequiresToken() throws Exception {
        mockMvc.perform(post(LOOKUP).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"municipalityCode\":\"212032\",\"sourceKey\":\"gifu_opendata\",\"sourceExternalIds\":[\"FAKE-TEST-212032-000000000001\"]}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void a03_encodedAdminPathWithoutTokenIs401() throws Exception {
        String body = request(true, okDeadline(), item("000000000002", 36.1, 137.2, ""));
        mockMvc.perform(post(URI.create("/api/%61dmin/toilets/import-municipal")).contentType(MediaType.APPLICATION_JSON)
                        .header("X-Payload-Sha256", sha(body)).content(body))
                .andExpect(status().isUnauthorized());
    }

    // ------------------------------------------------------------------ B：本文・検証・全部か無か
    @Test
    void b01_payloadShaMismatchMissingOrUppercaseIs400() throws Exception {
        String body = request(false, okDeadline(), item("000000000003", 36.1, 137.2, ""));
        send(body, TOKEN, sha(body + " ")).andExpect(status().isBadRequest());
        send(body, TOKEN, null).andExpect(status().isBadRequest());
        send(body, TOKEN, sha(body).toUpperCase()).andExpect(status().isBadRequest());
        assertThat(toiletRepository.count()).isZero();
    }

    @Test
    void b02_duplicateJsonKeyIs400() throws Exception {
        String body = request(false, okDeadline(), item("000000000004", 36.1, 137.2, "\"name\":\"二つ目の名前\""));
        send(body).andExpect(status().isBadRequest());
        assertThat(toiletRepository.count()).isZero();
    }

    @Test
    void b03_unknownFieldOrCleanlinessIs400() throws Exception {
        send(request(false, okDeadline(), item("000000000005", 36.1, 137.2, "\"cleanliness\":3"))).andExpect(status().isBadRequest());
        String withUnknownTop = request(false, okDeadline(), item("000000000006", 36.1, 137.2, "")).replace("{\"municipalityCode\"", "{\"note\":\"x\",\"municipalityCode\"");
        send(withUnknownTop).andExpect(status().isBadRequest());
        assertThat(toiletRepository.count()).isZero();
    }

    @Test
    void b04_notAfterPastOrTooFarIs400() throws Exception {
        send(request(false, NOW.minusSeconds(1).toString(), item("000000000007", 36.1, 137.2, ""))).andExpect(status().isBadRequest());
        send(request(false, NOW.plusSeconds(1801).toString(), item("000000000008", 36.1, 137.2, ""))).andExpect(status().isBadRequest());
        assertThat(toiletRepository.count()).isZero();
    }

    @Test
    void b05_usageConditions255IsAcceptedAnd256Is400() throws Exception {
        String u255 = "\"usageConditions\":\"" + "冬".repeat(255) + "\"";
        String u256 = "\"usageConditions\":\"" + "冬".repeat(256) + "\"";
        send(request(false, okDeadline(), item("000000000009", 36.1, 137.2, u255))).andExpect(status().isOk());
        send(request(false, okDeadline(), item("000000000010", 36.2, 137.3, u256))).andExpect(status().isBadRequest());
        assertThat(toiletRepository.count()).isOne();
        assertThat(toiletRepository.findAll().get(0).getUsageConditions()).hasSize(255);
    }

    @Test
    void b06_commitSavesAllRowsWithNullCleanlinessIdentityAndEquipment() throws Exception {
        String body = request(false, okDeadline(),
                item("000000000011", 36.10, 137.20, "\"usageConditions\":\"冬期利用不可\",\"equipment\":[\"WHEELCHAIR\",\"WHEELCHAIR\",\"OSTOMATE\"]"),
                item("000000000012", 36.20, 137.30, ""));
        send(body).andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome", is("COMMITTED")))
                .andExpect(jsonPath("$.insertedCount", is(2)))
                .andExpect(jsonPath("$.payloadSha256", is(sha(body))));
        assertThat(toiletRepository.count()).isEqualTo(2);
        Toilet t = toiletRepository.findBySourceKeyAndSourceExternalId("gifu_opendata", "FAKE-TEST-212032-000000000011").orElseThrow();
        assertThat(t.getCleanliness()).isNull();
        assertThat(t.getUsageConditions()).isEqualTo("冬期利用不可");
        assertThat(equipmentRepository.findByToilet_Id(t.getId())).extracting(Equipment::getType)
                .containsExactlyInAnyOrder(EquipmentType.WHEELCHAIR, EquipmentType.OSTOMATE);
    }

    @Test
    void b07_oneNearbyRowRejectsWholeRequestAndSavesNothing() throws Exception {
        Toilet existing = new Toilet();
        existing.setName("既存"); existing.setLat(36.30); existing.setLng(137.40);
        toiletRepository.save(existing);
        String body = request(false, okDeadline(),
                item("000000000013", 36.10, 137.20, ""),
                item("000000000014", 36.3001, 137.40, ""));
        send(body).andExpect(status().isConflict())
                .andExpect(jsonPath("$.outcome", is("REJECTED_NO_CHANGES")))
                .andExpect(jsonPath("$.insertedCount", is(0)))
                .andExpect(jsonPath("$.results[1].status", is("NEARBY_CONFLICT")))
                .andExpect(jsonPath("$.results[0].status", is("NOT_ATTEMPTED")));
        assertThat(toiletRepository.count()).isOne();
    }

    @Test
    void b08_alreadyImportedIdentityRejectsWholeRequest() throws Exception {
        send(request(false, okDeadline(), item("000000000015", 36.10, 137.20, ""))).andExpect(status().isOk());
        send(request(false, okDeadline(), item("000000000015", 36.10, 137.20, ""), item("000000000016", 36.50, 137.60, "")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.outcome", is("REJECTED_NO_CHANGES")));
        assertThat(toiletRepository.count()).isOne();
    }

    @Test
    void b09_dryRunSavesNothing() throws Exception {
        send(request(true, okDeadline(), item("000000000017", 36.10, 137.20, "\"equipment\":[\"WHEELCHAIR\"]")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.outcome", is("DRY_RUN_ALL_READY")));
        assertThat(toiletRepository.count()).isZero();
        assertThat(equipmentRepository.count()).isZero();
    }

    @Test
    void b10_deadlinePassingAfterFlushRollsBackEverything() throws Exception {
        // instant() の呼び出し：1＝検証、2＝ロックのあと、3＝保存の前、4＝flush のあと
        CLOCK.reset(4);
        send(request(false, okDeadline(), item("000000000018", 36.10, 137.20, "\"equipment\":[\"WHEELCHAIR\"]"),
                item("000000000019", 36.20, 137.30, "")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.outcome", is("EXPIRED_NO_CHANGES")));
        CLOCK.reset(0);
        assertThat(toiletRepository.count()).isZero();
        assertThat(equipmentRepository.count()).isZero();
    }

    @Test
    void b11_deadlinePassingAfterLockSavesNothing() throws Exception {
        CLOCK.reset(2);
        send(request(false, okDeadline(), item("000000000020", 36.10, 137.20, "")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.outcome", is("EXPIRED_NO_CHANGES")));
        CLOCK.reset(0);
        assertThat(toiletRepository.count()).isZero();
    }

    // ------------------------------------------------------------------ 照会・表示（GET の形）
    @Test
    void l01_lookupReturnsContentForPresentAndNullsForAbsent() throws Exception {
        send(request(false, okDeadline(), item("000000000021", 36.10, 137.20, "\"usageConditions\":\"冬期利用不可\""))).andExpect(status().isOk());
        String body = mockMvc.perform(post(LOOKUP).header("X-Admin-Token", TOKEN).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"municipalityCode\":\"212032\",\"sourceKey\":\"gifu_opendata\",\"sourceExternalIds\":[\"FAKE-TEST-212032-000000000021\",\"FAKE-TEST-212032-000000000099\"]}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        JsonNode n = objectMapper.readTree(body);
        assertThat(n.path("presentCount").asInt()).isEqualTo(1);
        assertThat(n.path("entries").get(0).path("usageConditions").asText()).isEqualTo("冬期利用不可");
        assertThat(n.path("entries").get(1).path("toiletId").isNull()).isTrue();
    }

    @Test
    void e01_publicGetShowsNullCleanlinessAndUsageConditions() throws Exception {
        send(request(false, okDeadline(), item("000000000022", 36.10, 137.20, "\"usageConditions\":\"冬期利用不可\""))).andExpect(status().isOk());
        Long id = toiletRepository.findBySourceKeyAndSourceExternalId("gifu_opendata", "FAKE-TEST-212032-000000000022").orElseThrow().getId();
        mockMvc.perform(get("/api/toilets/" + id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cleanliness", nullValue()))
                .andExpect(jsonPath("$.usageConditions", is("冬期利用不可")))
                .andExpect(jsonPath("$.sourceKey", is("gifu_opendata")));
    }
}
