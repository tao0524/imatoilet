package com.imatoilet.backend;

import org.junit.jupiter.api.Test;

import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 第80工程の案：京都市の出典（kyoto_opendata）の決まり。岐阜県と横浜市の決まりが前と同じであることも確かめる。 */
class MunicipalKyotoSourceTest {
    static final Pattern PID = Pattern.compile("^(?<code>[0-9]{6})-(?!000000)[0-9]{6}$");
    static final String KURL = "https://data.city.kyoto.lg.jp/dataset/00307/";
    static final String YURL = "https://www.city.yokohama.lg.jp/kurashi/sumai-kurashi/gomi-recycle/shinyo/toilet.html";
    static final String GURL = "https://gifu-opendata.pref.gifu.lg.jp/dataset/c212032-016";

    static MunicipalImportPolicy production() {
        return new MunicipalImportConfig().municipalImportPolicy(500, false, PID.pattern());
    }

    static void refused(String key, String ext, String code) {
        assertThatThrownBy(() -> MunicipalImportValidator.validateExternalIdentity(key, ext, code, production(), ""))
                .as(key + " " + ext + " " + code).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void k01_onlyKyotoCityAndItsDatasetPageAreAccepted() {
        MunicipalImportPolicy p = production();
        MunicipalImportValidator.validateExternalIdentity("kyoto_opendata", "261009-000001", "261009", p, "");
        MunicipalImportPolicy.SourceRule r = p.sourceRules().get("kyoto_opendata");
        assertThat(r.urlMatches(KURL, "261009")).isTrue();
        for (String url : new String[]{KURL + "?id=1", KURL.replace("https", "http"), "https://data.city.kyoto.lg.jp/dataset/00307",
                "https://data.city.kyoto.lg.jp/dataset/00308/", "https://data.city.kyoto.lg.jp/resource/?id=20314", "https://dataxcity.kyoto.lg.jp/dataset/00307/", YURL, GURL, "", KURL + "\n"}) {
            assertThat(r.urlMatches(url, "261009")).as(url).isFalse();
        }
        assertThat(r.urlMatches(null, "261009")).isFalse();
        for (String code : new String[]{"260002", "261017", "262013", "141003", "212032"}) {
            assertThat(r.urlMatches(KURL, code)).as(code).isFalse();
        }
    }

    @Test
    void k02_otherIdFormsAndOtherMunicipalitiesAreRefused() {
        for (String ext : new String[]{"仮-261009-0001", "261009-0001", "261009-000000", "（未発行）", " 261009-000001", "261009-000001\n",
                "26100-000001", "141003-000001", "FAKE-TEST-261009-000000000001"}) {
            refused("kyoto_opendata", ext, "261009");
        }
        for (String code : new String[]{"260002", "261017", "262013", "141003", "212032", "131199"}) {
            refused("kyoto_opendata", code + "-000001", code);
        }
        refused("gifu_opendata", "261009-000001", "261009");
        refused("yokohama_opendata", "261009-000001", "261009");
        refused("（未決）", "261009-000001", "261009");
    }

    @Test
    void k03_gifuAndYokohamaAreTheSameAsBefore() {
        MunicipalImportPolicy p = production();
        for (String code : new String[]{"212032", "212024", "214213"}) {
            MunicipalImportValidator.validateExternalIdentity("gifu_opendata", code + "-000001", code, p, "");
            assertThat(p.sourceRules().get("gifu_opendata").urlMatches(GURL, code)).isEqualTo(code.equals("212032"));
        }
        MunicipalImportValidator.validateExternalIdentity("yokohama_opendata", "141003-000071", "141003", p, "");
        assertThat(p.sourceRules().get("yokohama_opendata").urlMatches(YURL, "141003")).isTrue();
        assertThat(p.sourceRules().get("yokohama_opendata").urlMatches(KURL, "141003")).isFalse();
        assertThat(p.sourceRules()).hasSize(3);
        assertThat(MunicipalImportPolicy.provisionalDefault(false).sourceRules().keySet()).containsExactly("gifu_opendata");
    }
}
