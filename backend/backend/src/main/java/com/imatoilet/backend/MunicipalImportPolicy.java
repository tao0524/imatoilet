package com.imatoilet.backend;

import java.util.Map;
import java.util.regex.Pattern;

/**
 * 自治体用の取り込みの決まり。
 * - maxItems：1回の上限（500。負荷試験のあとで見直す。分割送信はしない）
 * - sourceKeyPrefectures：sourceKey → 全国地方公共団体コードの頭（岐阜＝21 の2桁。横浜市＝141003・京都市＝261009 のように6桁なら、その自治体だけ）
 * - datasetUrlPattern：岐阜県の sourceUrl の形。名前付きグループ code が自治体コードと一致すること
 * - sourceRules：sourceKey ごとの決まり（頭のコードと sourceUrl の形）。岐阜県は上の2つから作り、動きは前と同じ。
 *   sourceUrl の形に名前付きグループ code がないときは、頭のコードを6桁（1つの自治体）にしなければならない。
 * - permanentIdPattern：本番の恒久 ID の形。ID 承認の前は null（＝本番の ID はすべて拒否）
 * - allowTestIds：FAKE-TEST-<6桁>-<12桁16進> を通すか（試験の設定だけ true）
 */
public final class MunicipalImportPolicy {
    public static final Pattern FAKE_TEST_ID = Pattern.compile("^FAKE-TEST-(?<code>[0-9]{6})-[0-9a-f]{12}$");
    public static final Pattern MUNICIPALITY_CODE = Pattern.compile("^[0-9]{6}$");
    public static final Pattern FACILITY_CATEGORY =
            Pattern.compile("^(station|commercial|convenience|park|public|medical|hotel_tourism|other)?$");

    /** 出典ごとの決まり。codePrefix は自治体コードの頭。urlPattern に code がないときは codePrefix が6桁。 */
    public record SourceRule(String codePrefix, Pattern urlPattern) {
        public SourceRule {
            if (codePrefix == null || !codePrefix.matches("^[0-9]{2,6}$")) {
                throw new IllegalArgumentException("codePrefix は数字2〜6桁");
            }
            if (urlPattern == null) throw new IllegalArgumentException("urlPattern が要る");
            if (!urlPattern.pattern().contains("(?<code>") && codePrefix.length() != 6) {
                throw new IllegalArgumentException("sourceUrl の形に code がないときは、codePrefix を6桁にする");
            }
        }

        /** sourceUrl がこの出典の、当該自治体の URL か。 */
        public boolean urlMatches(String sourceUrl, String code) {
            if (sourceUrl == null) return false;
            java.util.regex.Matcher m = urlPattern.matcher(sourceUrl);
            if (!m.matches()) return false;
            return urlPattern.pattern().contains("(?<code>") ? code.equals(m.group("code")) : code.equals(codePrefix);
        }
    }

    /** 横浜市の公衆トイレ一覧（横浜市の掲載ページ。CC BY 4.0）。第77工程の案。 */
    public static final String YOKOHAMA_SOURCE_KEY = "yokohama_opendata";
    public static final SourceRule YOKOHAMA_RULE = new SourceRule("141003",
            Pattern.compile("^https://www\\.city\\.yokohama\\.lg\\.jp/kurashi/sumai-kurashi/gomi-recycle/shinyo/toilet\\.html$"));

    /** 京都市の公衆トイレ一覧（京都市オープンデータのデータセット 00307 のページ。CC-BY 4.0、著作権者 京都市）。第80工程の案。 */
    public static final String KYOTO_SOURCE_KEY = "kyoto_opendata";
    public static final SourceRule KYOTO_RULE = new SourceRule("261009",
            Pattern.compile("^https://data\\.city\\.kyoto\\.lg\\.jp/dataset/00307/$"));

    private final int maxItems;
    private final Map<String, String> sourceKeyPrefectures;
    private final Pattern datasetUrlPattern;
    private final Pattern permanentIdPattern;
    private final boolean allowTestIds;
    private final Map<String, SourceRule> sourceRules;
    /** 受付期限は「いま」から何秒先までか（1800 秒＝承認の最長と同じ）。 */
    public static final long MAX_NOT_AFTER_AHEAD_SECONDS = 1800;

    public MunicipalImportPolicy(int maxItems, Map<String, String> sourceKeyPrefectures,
                                 Pattern datasetUrlPattern, Pattern permanentIdPattern,
                                 boolean allowTestIds) {
        this(maxItems, sourceKeyPrefectures, datasetUrlPattern, permanentIdPattern, allowTestIds, Map.of());
    }

    /** extraRules：岐阜県のほかに受け付ける出典（sourceKey → 決まり）。岐阜県の sourceKey と重なってはいけない。 */
    public MunicipalImportPolicy(int maxItems, Map<String, String> sourceKeyPrefectures,
                                 Pattern datasetUrlPattern, Pattern permanentIdPattern,
                                 boolean allowTestIds, Map<String, SourceRule> extraRules) {
        if (maxItems < 1) throw new IllegalArgumentException("maxItems must be positive");
        if (sourceKeyPrefectures.containsKey("osm")) {
            throw new IllegalArgumentException("osm は自治体用の口では扱わない");
        }
        this.maxItems = maxItems;
        this.sourceKeyPrefectures = Map.copyOf(sourceKeyPrefectures);
        this.datasetUrlPattern = datasetUrlPattern;
        // 恒久 ID の形には、自治体コードを取り出す名前付きグループ code が要る（ないと起動時に止まる）
        if (permanentIdPattern != null && !permanentIdPattern.pattern().contains("(?<code>")) {
            throw new IllegalArgumentException("permanentIdPattern には名前付きグループ code が要る");
        }
        this.permanentIdPattern = permanentIdPattern;
        this.allowTestIds = allowTestIds;
        if (extraRules.containsKey("osm")) throw new IllegalArgumentException("osm は自治体用の口では扱わない");
        Map<String, SourceRule> rules = new java.util.HashMap<>();
        for (Map.Entry<String, String> e : sourceKeyPrefectures.entrySet()) {
            rules.put(e.getKey(), new SourceRule(e.getValue(), datasetUrlPattern));
        }
        for (Map.Entry<String, SourceRule> e : extraRules.entrySet()) {
            if (rules.containsKey(e.getKey())) throw new IllegalArgumentException("sourceKey が重なっている: " + e.getKey());
            rules.put(e.getKey(), e.getValue());
        }
        this.sourceRules = Map.copyOf(rules);
    }

    /** 既定値（岐阜県オープンデータカタログだけ）。 */
    public static MunicipalImportPolicy provisionalDefault(boolean allowTestIds) {
        return new MunicipalImportPolicy(500, Map.of("gifu_opendata", "21"),
                Pattern.compile("^https://gifu-opendata\\.pref\\.gifu\\.lg\\.jp/dataset/c(?<code>[0-9]{6})-[0-9]{3}$"),
                null, allowTestIds);
    }

    public int maxItems() { return maxItems; }
    public Map<String, String> sourceKeyPrefectures() { return sourceKeyPrefectures; }
    public Pattern datasetUrlPattern() { return datasetUrlPattern; }
    public Pattern permanentIdPattern() { return permanentIdPattern; }
    public boolean allowTestIds() { return allowTestIds; }
    public Map<String, SourceRule> sourceRules() { return sourceRules; }
}
