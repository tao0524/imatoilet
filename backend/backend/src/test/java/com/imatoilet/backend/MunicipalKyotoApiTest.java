package com.imatoilet.backend;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import java.nio.charset.StandardCharsets;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 第80工程の案：京都市の出典を、本物の口（Spring Boot・H2）で確かめる。試験用 ID だけを使い、dryRun で送る。 */
@SpringBootTest(properties = "imatoilet.municipal-import.allow-test-ids=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MunicipalKyotoApiTest {
    static final String KURL = "https://data.city.kyoto.lg.jp/dataset/00307/";
    @Autowired MockMvc mockMvc;
    @Autowired ToiletRepository toiletRepository;

    @AfterEach
    void tearDown() { toiletRepository.deleteAll(); }

    ResultActions send(String code, String key, String ext, String url) throws Exception {
        String body = "{\"municipalityCode\":\"" + code + "\",\"expectedCount\":1,\"dryRun\":true,\"notAfter\":\""
                + Instant.now().plusSeconds(600) + "\",\"toilets\":[{\"name\":\"試験トイレ\",\"lat\":34.9947321,\"lng\":135.78270614,"
                + "\"address\":\"京都府京都市東山区清水1丁目\",\"source\":\"京都市\",\"sourceUrl\":\"" + url + "\","
                + "\"sourceKey\":\"" + key + "\",\"sourceExternalId\":\"" + ext + "\"}]}";
        String sha = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                .digest(body.getBytes(StandardCharsets.UTF_8)));
        return mockMvc.perform(post("/api/admin/toilets/import-municipal").contentType(MediaType.APPLICATION_JSON)
                .header("X-Admin-Token", "test-admin-token").header("X-Payload-Sha256", sha)
                .content(body.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void ka01_kyotoDryRunIsReadyWithItsPage() throws Exception {
        send("261009", "kyoto_opendata", "FAKE-TEST-261009-000000000001", KURL)
                .andExpect(status().isOk()).andExpect(jsonPath("$.outcome", is("DRY_RUN_ALL_READY")));
        assertThat(toiletRepository.count()).isZero();
    }

    @Test
    void ka02_otherUrlsAreRefused() throws Exception {
        for (String url : new String[]{KURL + "?a=1", KURL.replace("https", "http"),
                "https://gifu-opendata.pref.gifu.lg.jp/dataset/c212032-016", "https://data.city.kyoto.lg.jp/"}) {
            send("261009", "kyoto_opendata", "FAKE-TEST-261009-000000000002", url)
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message", containsString("sourceUrl")));
        }
    }

    @Test
    void ka03_provisionalMarkAndUndecidedKeyAreRefused() throws Exception {
        send("261009", "kyoto_opendata", "仮-261009-0001", KURL).andExpect(status().isBadRequest());
        send("261009", "（未決）", "FAKE-TEST-261009-000000000003", KURL).andExpect(status().isBadRequest());
        send("212032", "kyoto_opendata", "FAKE-TEST-212032-000000000004", KURL).andExpect(status().isBadRequest());
        assertThat(toiletRepository.count()).isZero();
    }
}
