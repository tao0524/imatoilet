package com.imatoilet.backend;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 第81工程の案：静岡県の出典（shizuoka_opendata）。1つの出典から多くの市町を、データセットの番号と自治体コードの対応表で受け付ける。 */
class MunicipalShizuokaSourceTest {
    static final Pattern PID = Pattern.compile("^(?<code>[0-9]{6})-(?!000000)[0-9]{6}$");
    static final String[][] TABLE = {
            {"12493", "221007"},
            {"9155", "222038"},
            {"10770", "222062"},
            {"9573", "222089"},
            {"10911", "222127"},
            {"9776", "222135"},
            {"10239", "222143"},
            {"9490", "222151"},
            {"9500", "222194"},
            {"10922", "222208"},
            {"12251", "222216"},
            {"12973", "222224"},
            {"8706", "222232"},
            {"11012", "222241"},
            {"fuji-1027", "222259"},
            {"9850", "222267"},
            {"8079", "223069"},
            {"10228", "223255"},
            {"9619", "223425"},
            {"8299", "223441"},
            {"12665", "224618"}
    };

    static String url(String dataset) { return "https://opendata.pref.shizuoka.jp/dataset/" + dataset + ".html"; }

    static MunicipalImportPolicy production() {
        return new MunicipalImportConfig().municipalImportPolicy(500, false, PID.pattern());
    }

    static void refused(String key, String ext, String code) {
        assertThatThrownBy(() -> MunicipalImportValidator.validateExternalIdentity(key, ext, code, production(), ""))
                .as(key + " " + ext + " " + code).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void s01_everyListIsAcceptedOnlyForItsOwnMunicipality() {
        MunicipalImportPolicy.SourceRule r = production().sourceRules().get("shizuoka_opendata");
        Map<String, String> want = new HashMap<>();
        for (String[] row : TABLE) want.put(row[0], row[1]);
        assertThat(r.datasetCodes()).isEqualTo(want);
        assertThat(new HashSet<>(want.values())).hasSize(want.size());
        for (String[] row : TABLE) {
            MunicipalImportValidator.validateExternalIdentity("shizuoka_opendata", row[1] + "-000001", row[1], production(), "");
            for (String[] other : TABLE) {
                assertThat(r.urlMatches(url(row[0]), other[1])).as(row[0] + " " + other[1]).isEqualTo(row[1].equals(other[1]));
            }
        }
    }

    @Test
    void s02_otherUrlsAreRefused() {
        MunicipalImportPolicy.SourceRule r = production().sourceRules().get("shizuoka_opendata");
        String ok = url("10239");
        assertThat(r.urlMatches(ok, "222143")).isTrue();
        for (String u : new String[]{ok + "?a=1", ok + "#x", ok + "\n", ok.replace("https", "http"), ok.replace(".html", ""), ok.replace(".html", "/"), ok.replace("opendata.pref", "opendataxpref"),
                url("10239/../9776"), url("12649"), url("8905"), url("11704"), url("12491"), url("99999"), url("fuji-10239"), url(""), "https://opendata.pref.shizuoka.jp/", "",
                "https://data.city.kyoto.lg.jp/dataset/00307/", "https://gifu-opendata.pref.gifu.lg.jp/dataset/c212032-016"}) {
            assertThat(r.urlMatches(u, "222143")).as(u).isFalse();
        }
        assertThat(r.urlMatches(null, "222143")).isFalse();
        assertThat(r.urlMatches(ok, null)).isFalse();
    }

    @Test
    void s03_municipalitiesNotInTheTableAreRefusedEvenInTheSamePrefecture() {
        for (String code : new String[]{"220001", "222071", "222119", "222054", "222097", "221301", "212032", "141003", "261009"}) {
            refused("shizuoka_opendata", code + "-000001", code);
        }
        for (String key : new String[]{"gifu_opendata", "yokohama_opendata", "kyoto_opendata", "（未決）", "osm"}) refused(key, "222143-000001", "222143");
        for (String ext : new String[]{"222143-000000", "222143-0001", "222135-000001", "仮-222143-0001", "222143-000001\n", "FAKE-TEST-222143-000000000001"}) {
            refused("shizuoka_opendata", ext, "222143");
        }
    }

    @Test
    void s04_theTableAndThePatternMustComeTogether() {
        Pattern byDataset = Pattern.compile("^https://x/(?<dataset>[0-9]+)$");
        Pattern byCode = Pattern.compile("^https://x/(?<code>[0-9]{6})$");
        Pattern both = Pattern.compile("^https://x/(?<code>[0-9]{6})/(?<dataset>[0-9]+)$");
        Map<String, String> t = Map.of("1", "222143");
        assertThat(new MunicipalImportPolicy.SourceRule("22", byDataset, t).urlMatches("https://x/1", "222143")).isTrue();
        assertThatThrownBy(() -> new MunicipalImportPolicy.SourceRule("22", byDataset)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new MunicipalImportPolicy.SourceRule("22", byCode, t)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new MunicipalImportPolicy.SourceRule("22", both, t)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new MunicipalImportPolicy.SourceRule("22", byDataset, Map.of("1", "212032"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new MunicipalImportPolicy.SourceRule("22", byDataset, Map.of("1", "2221"))).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new MunicipalImportPolicy.SourceRule("22", Pattern.compile("^https://x/$"))).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void s05_theEarlierSourcesAreTheSameAsBefore() {
        MunicipalImportPolicy p = production();
        for (String code : new String[]{"212032", "212024", "214213"}) {
            MunicipalImportValidator.validateExternalIdentity("gifu_opendata", code + "-000001", code, p, "");
            assertThat(p.sourceRules().get("gifu_opendata").urlMatches("https://gifu-opendata.pref.gifu.lg.jp/dataset/c212032-016", code)).isEqualTo(code.equals("212032"));
        }
        MunicipalImportValidator.validateExternalIdentity("yokohama_opendata", "141003-000071", "141003", p, "");
        MunicipalImportValidator.validateExternalIdentity("kyoto_opendata", "261009-000136", "261009", p, "");
        assertThat(p.sourceRules().get("kyoto_opendata").urlMatches("https://data.city.kyoto.lg.jp/dataset/00307/", "261009")).isTrue();
        assertThat(p.sourceRules().keySet()).containsExactlyInAnyOrder("gifu_opendata", "yokohama_opendata", "kyoto_opendata", "shizuoka_opendata", "chiba_opendata", "saitama_opendata");
    }
}
