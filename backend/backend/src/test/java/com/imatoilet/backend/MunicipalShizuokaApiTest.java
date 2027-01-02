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

/** 第81工程の案：静岡県の出典を、本物の口（Spring Boot・H2）で確かめる。試験用 ID だけを使い、dryRun で送る。 */
@SpringBootTest(properties = "imatoilet.municipal-import.allow-test-ids=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MunicipalShizuokaApiTest {
    static final String SURL = "https://opendata.pref.shizuoka.jp/dataset/10239.html";
    @Autowired MockMvc mockMvc;
    @Autowired ToiletRepository toiletRepository;

    @AfterEach
    void tearDown() { toiletRepository.deleteAll(); }

    ResultActions send(String code, String key, String ext, String url) throws Exception {
        String body = "{\"municipalityCode\":\"" + code + "\",\"expectedCount\":1,\"dryRun\":true,\"notAfter\":\""
                + Instant.now().plusSeconds(600) + "\",\"toilets\":[{\"name\":\"試験トイレ\",\"lat\":34.8675,\"lng\":138.2577,"
                + "\"address\":\"静岡県藤枝市岡出山1丁目\",\"source\":\"藤枝市（静岡県オープンデータカタログ経由）\",\"sourceUrl\":\"" + url + "\","
                + "\"sourceKey\":\"" + key + "\",\"sourceExternalId\":\"" + ext + "\"}]}";
        String sha = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                .digest(body.getBytes(StandardCharsets.UTF_8)));
        return mockMvc.perform(post("/api/admin/toilets/import-municipal").contentType(MediaType.APPLICATION_JSON)
                .header("X-Admin-Token", "test-admin-token").header("X-Payload-Sha256", sha)
                .content(body.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void sa01_twoMunicipalitiesOfTheSameSourceAreReadyWithTheirOwnLists() throws Exception {
        send("222143", "shizuoka_opendata", "FAKE-TEST-222143-000000000001", SURL)
                .andExpect(status().isOk()).andExpect(jsonPath("$.outcome", is("DRY_RUN_ALL_READY")));
        send("222259", "shizuoka_opendata", "FAKE-TEST-222259-000000000001", "https://opendata.pref.shizuoka.jp/dataset/fuji-1027.html")
                .andExpect(status().isOk()).andExpect(jsonPath("$.outcome", is("DRY_RUN_ALL_READY")));
        assertThat(toiletRepository.count()).isZero();
    }

    @Test
    void sa02_aListOfAnotherMunicipalityIsRefused() throws Exception {
        for (String url : new String[]{SURL + "?a=1", SURL.replace("https", "http"), SURL.replace("10239", "9776"), SURL.replace("10239", "12649"), "https://data.city.kyoto.lg.jp/dataset/00307/"}) {
            send("222143", "shizuoka_opendata", "FAKE-TEST-222143-000000000002", url)
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message", containsString("sourceUrl")));
        }
    }

    @Test
    void sa03_municipalitiesNotInTheTableAreRefused() throws Exception {
        send("222071", "shizuoka_opendata", "FAKE-TEST-222071-000000000001", "https://opendata.pref.shizuoka.jp/dataset/8905.html").andExpect(status().isBadRequest());
        send("222143", "kyoto_opendata", "FAKE-TEST-222143-000000000003", SURL).andExpect(status().isBadRequest());
        send("222143", "shizuoka_opendata", "仮-222143-0001", SURL).andExpect(status().isBadRequest());
        assertThat(toiletRepository.count()).isZero();
    }
}
