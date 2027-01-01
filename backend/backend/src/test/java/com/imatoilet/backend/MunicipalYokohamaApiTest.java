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

/** 第77工程の案：横浜市の出典を、本物の口（Spring Boot・H2）で確かめる。試験用 ID だけを使い、dryRun で送る。 */
@SpringBootTest(properties = "imatoilet.municipal-import.allow-test-ids=true")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MunicipalYokohamaApiTest {
    static final String YURL = "https://www.city.yokohama.lg.jp/kurashi/sumai-kurashi/gomi-recycle/shinyo/toilet.html";
    @Autowired MockMvc mockMvc;
    @Autowired ToiletRepository toiletRepository;

    @AfterEach
    void tearDown() { toiletRepository.deleteAll(); }

    ResultActions send(String code, String key, String ext, String url) throws Exception {
        String body = "{\"municipalityCode\":\"" + code + "\",\"expectedCount\":1,\"dryRun\":true,\"notAfter\":\""
                + Instant.now().plusSeconds(600) + "\",\"toilets\":[{\"name\":\"試験トイレ\",\"lat\":35.50376764,\"lng\":139.6801832,"
                + "\"address\":\"神奈川県横浜市鶴見区潮田町1-1\",\"source\":\"横浜市\",\"sourceUrl\":\"" + url + "\","
                + "\"sourceKey\":\"" + key + "\",\"sourceExternalId\":\"" + ext + "\"}]}";
        String sha = java.util.HexFormat.of().formatHex(java.security.MessageDigest.getInstance("SHA-256")
                .digest(body.getBytes(StandardCharsets.UTF_8)));
        return mockMvc.perform(post("/api/admin/toilets/import-municipal").contentType(MediaType.APPLICATION_JSON)
                .header("X-Admin-Token", "test-admin-token").header("X-Payload-Sha256", sha)
                .content(body.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void ya01_yokohamaDryRunIsReadyWithItsPage() throws Exception {
        send("141003", "yokohama_opendata", "FAKE-TEST-141003-000000000001", YURL)
                .andExpect(status().isOk()).andExpect(jsonPath("$.outcome", is("DRY_RUN_ALL_READY")));
        assertThat(toiletRepository.count()).isZero();
    }

    @Test
    void ya02_otherUrlsAreRefused() throws Exception {
        for (String url : new String[]{YURL + "?a=1", YURL.replace("https", "http"),
                "https://gifu-opendata.pref.gifu.lg.jp/dataset/c212032-016", "https://www.city.yokohama.lg.jp/"}) {
            send("141003", "yokohama_opendata", "FAKE-TEST-141003-000000000002", url)
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.message", containsString("sourceUrl")));
        }
    }

    @Test
    void ya03_provisionalMarkAndUndecidedKeyAreRefused() throws Exception {
        send("141003", "yokohama_opendata", "仮-141003-0001", YURL).andExpect(status().isBadRequest());
        send("141003", "（未決）", "FAKE-TEST-141003-000000000003", YURL).andExpect(status().isBadRequest());
        send("212032", "yokohama_opendata", "FAKE-TEST-212032-000000000004", YURL).andExpect(status().isBadRequest());
        assertThat(toiletRepository.count()).isZero();
    }
}
