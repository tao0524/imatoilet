package com.imatoilet.backend;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** 第82工程の案：千葉県・埼玉県のオープンデータのサイトの市町の一覧（データセットの番号と自治体コードの対応表）。 */
class MunicipalChibaSaitamaSourceTest {
    static final Pattern PID = Pattern.compile("^(?<code>[0-9]{6})-(?!000000)[0-9]{6}$");
    static final String[][] CHIBA = {
            {"2419", "122025"},
            {"3050", "122050"},
            {"3469", "122203"},
            {"3754", "122271"},
            {"3898", "122351"},
            {"4046", "123293"},
            {"4053", "123471"}
    };
    static final String[][] SAITAMA = {
            {"14", "112011"},
            {"1480", "112119"},
            {"3055", "112143"},
            {"1004", "112151"},
            {"1081", "112178"},
            {"153", "112194"},
            {"531", "112224"},
            {"885", "112291"},
            {"203", "112305"},
            {"2530", "112399"}
    };

    static MunicipalImportPolicy production() {
        return new MunicipalImportConfig().municipalImportPolicy(500, false, PID.pattern());
    }

    static String url(String pref, String dataset) { return "https://opendata.pref." + pref + ".lg.jp/datasets/" + dataset; }

    static void everyListIsAcceptedOnlyForItsOwnTown(String pref, String key, String[][] table) {
        MunicipalImportPolicy.SourceRule r = production().sourceRules().get(key);
        Map<String, String> want = new HashMap<>();
        for (String[] row : table) want.put(row[0], row[1]);
        assertThat(want).hasSize(table.length);
        assertThat(r.datasetCodes()).isEqualTo(want);
        for (String[] row : table) {
            MunicipalImportValidator.validateExternalIdentity(key, row[1] + "-000001", row[1], production(), "");
            for (String[] other : table) {
                assertThat(r.urlMatches(url(pref, row[0]), other[1])).as(row[0] + " " + other[1]).isEqualTo(row[1].equals(other[1]));
            }
        }
    }

    static void refused(String key, String ext, String code) {
        assertThatThrownBy(() -> MunicipalImportValidator.validateExternalIdentity(key, ext, code, production(), ""))
                .as(key + " " + ext + " " + code).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void cs01_everyListIsAcceptedOnlyForItsOwnMunicipality() {
        everyListIsAcceptedOnlyForItsOwnTown("chiba", "chiba_opendata", CHIBA);
        everyListIsAcceptedOnlyForItsOwnTown("saitama", "saitama_opendata", SAITAMA);
    }

    @Test
    void cs02_otherUrlsAreRefused() {
        MunicipalImportPolicy.SourceRule r = production().sourceRules().get("chiba_opendata");
        String ok = url("chiba", "3469");
        assertThat(r.urlMatches(ok, "122203")).isTrue();
        for (String u : new String[]{ok + "/", ok + "?a=1", ok + "#x", ok + "\n", ok.replace("https", "http"), ok.replace("opendata.pref", "opendataxpref"), url("saitama", "3469"),
                url("chiba", "3289"), url("chiba", "3859"), url("chiba", "3645"), url("chiba", "3726"), url("chiba", "99999"), url("chiba", ""), "",
                "https://opendata.pref.chiba.lg.jp/resource_download/3469", "https://opendata.pref.shizuoka.jp/dataset/3469.html"}) {
            assertThat(r.urlMatches(u, "122203")).as(u).isFalse();
        }
        assertThat(r.urlMatches(null, "122203")).isFalse();
    }

    @Test
    void cs03_townsNotInTheTableAndOtherKeysAreRefused() {
        for (String code : new String[]{"120006", "122033", "122211", "122319", "122394", "112224", "222143"}) refused("chiba_opendata", code + "-000001", code);
        for (String code : new String[]{"110001", "112032", "112020", "122203", "261009"}) refused("saitama_opendata", code + "-000001", code);
        for (String key : new String[]{"saitama_opendata", "shizuoka_opendata", "gifu_opendata", "osm"}) refused(key, "122203-000001", "122203");
        for (String ext : new String[]{"122203-000000", "122203-0001", "122025-000001", "FAKE-TEST-122203-000000000001"}) refused("chiba_opendata", ext, "122203");
    }
}
