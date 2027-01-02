package com.imatoilet.backend;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
import java.util.Map;
import java.util.regex.Pattern;

/** 決まりの値。本番の設定では試験用 ID を通さない。恒久 ID の形は設定で与える。 */
@Configuration
public class MunicipalImportConfig {
    /** 受付期限の確認に使う時計（試験では固定の時計に差しかえる）。 */
    @Bean
    public Clock municipalImportClock() {
        return Clock.systemUTC();
    }

    @Bean
    public MunicipalImportPolicy municipalImportPolicy(
            @Value("${imatoilet.municipal-import.max-items:500}") int maxItems,
            @Value("${imatoilet.municipal-import.allow-test-ids:false}") boolean allowTestIds,
            @Value("${imatoilet.municipal-import.permanent-id-pattern:}") String permanentIdPattern) {
        return new MunicipalImportPolicy(maxItems, Map.of("gifu_opendata", "21"),
                Pattern.compile("^https://gifu-opendata\\.pref\\.gifu\\.lg\\.jp/dataset/c(?<code>[0-9]{6})-[0-9]{3}$"),
                permanentIdPattern.isBlank() ? null : Pattern.compile(permanentIdPattern),
                allowTestIds,
                Map.of(MunicipalImportPolicy.YOKOHAMA_SOURCE_KEY, MunicipalImportPolicy.YOKOHAMA_RULE,
                        MunicipalImportPolicy.KYOTO_SOURCE_KEY, MunicipalImportPolicy.KYOTO_RULE,
                        MunicipalImportPolicy.SHIZUOKA_SOURCE_KEY, MunicipalImportPolicy.SHIZUOKA_RULE,
                        MunicipalImportPolicy.CHIBA_SOURCE_KEY, MunicipalImportPolicy.CHIBA_RULE,
                        MunicipalImportPolicy.SAITAMA_SOURCE_KEY, MunicipalImportPolicy.SAITAMA_RULE));
    }
}
