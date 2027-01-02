package com.imatoilet.backend;

import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 第77工程の案：横浜市の出典（yokohama_opendata）の決まり。岐阜県の決まりが前と同じであることも確かめる。 */
class MunicipalYokohamaSourceTest {
    static final Pattern PID = Pattern.compile("^(?<code>[0-9]{6})-(?!000000)[0-9]{6}$");
    static final String YURL = "https://www.city.yokohama.lg.jp/kurashi/sumai-kurashi/gomi-recycle/shinyo/toilet.html";
    static final String GURL = "https://gifu-opendata.pref.gifu.lg.jp/dataset/c212032-016";

    static MunicipalImportPolicy production() {
        return new MunicipalImportConfig().municipalImportPolicy(500, false, PID.pattern());
    }

    static void ok(String key, String ext, String code, String url, MunicipalImportPolicy p) {
        MunicipalImportValidator.validateExternalIdentity(key, ext, code, p, "");
        assertThat(p.sourceRules().get(key).urlMatches(url, code)).isTrue();
    }

    @Test
    void y01_yokohamaPermanentFormIsAcceptedOnlyFor141003AndItsPage() {
        MunicipalImportPolicy p = production();
        ok("yokohama_opendata", "141003-000001", "141003", YURL, p);
        MunicipalImportPolicy.SourceRule r = p.sourceRules().get("yokohama_opendata");
        assertThat(r.urlMatches(YURL + "?x=1", "141003")).isFalse();
        assertThat(r.urlMatches(YURL.replace("https", "http"), "141003")).isFalse();
        assertThat(r.urlMatches(GURL, "141003")).isFalse();
        assertThat(r.urlMatches(YURL, "141500")).isFalse();
    }

    @Test
    void y02_provisionalMarksAndOtherFormsAreRefused() {
        MunicipalImportPolicy p = production();
        for (String ext : new String[]{"仮-141003-0001", "141003-0001", "141003-000000", "（未発行）", " 141003-000001", "141003-000001\n"}) {
            assertThatThrownBy(() -> MunicipalImportValidator.validateExternalIdentity("yokohama_opendata", ext, "141003", p, ""))
                    .as(ext).isInstanceOf(IllegalArgumentException.class);
        }
        assertThatThrownBy(() -> MunicipalImportValidator.validateExternalIdentity("（未決）", "141003-000001", "141003", p, ""))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> MunicipalImportValidator.validateExternalIdentity("yokohama_opendata", "FAKE-TEST-141003-000000000001", "141003", p, ""))
                .hasMessageContaining("試験用 ID は受け付けません");
    }

    @Test
    void y03_yokohamaKeyIsRefusedForOtherMunicipalitiesAndGifuKeyForYokohama() {
        MunicipalImportPolicy p = production();
        for (String code : new String[]{"212032", "212024", "214213", "141500", "140000", "131199"}) {
            assertThatThrownBy(() -> MunicipalImportValidator.validateExternalIdentity("yokohama_opendata", code + "-000001", code, p, ""))
                    .as(code).hasMessageContaining("sourceKey");
        }
        assertThatThrownBy(() -> MunicipalImportValidator.validateExternalIdentity("gifu_opendata", "141003-000001", "141003", p, ""))
                .hasMessageContaining("sourceKey");
        assertThatThrownBy(() -> MunicipalImportValidator.validateExternalIdentity("yokohama_opendata", "212032-000001", "141003", p, ""))
                .hasMessageContaining("自治体が一致しません");
    }

    @Test
    void y04_gifuRulesAreTheSameAsBefore() {
        MunicipalImportPolicy p = production();
        for (String code : new String[]{"212032", "212024", "214213"}) {
            ok("gifu_opendata", code + "-000001", code, "https://gifu-opendata.pref.gifu.lg.jp/dataset/c" + code + "-016", p);
            assertThat(p.sourceRules().get("gifu_opendata").urlMatches(GURL, code)).isEqualTo(code.equals("212032"));
        }
        assertThat(p.sourceKeyPrefectures()).isEqualTo(Map.of("gifu_opendata", "21"));
        assertThat(p.sourceRules().keySet()).containsExactlyInAnyOrder("gifu_opendata", "yokohama_opendata", "kyoto_opendata", "shizuoka_opendata", "chiba_opendata", "saitama_opendata");
        assertThat(MunicipalImportPolicy.provisionalDefault(false).sourceRules().keySet()).containsExactly("gifu_opendata");
    }

    @Test
    void y05_ruleConstructionRefusesLooseRules() {
        assertThatThrownBy(() -> new MunicipalImportPolicy.SourceRule("14", Pattern.compile("^https://example\\.jp/x$")))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new MunicipalImportPolicy(500, Map.of("gifu_opendata", "21"), Pattern.compile("^(?<code>x)$"), null, false,
                Map.of("gifu_opendata", MunicipalImportPolicy.YOKOHAMA_RULE))).hasMessageContaining("重なっている");
        assertThatThrownBy(() -> new MunicipalImportPolicy(500, Map.of("gifu_opendata", "21"), Pattern.compile("^(?<code>x)$"), null, false,
                Map.of("osm", MunicipalImportPolicy.YOKOHAMA_RULE))).hasMessageContaining("osm");
    }
}
