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
 *   1つのカタログに多くの市町の一覧があり、URL にデータセットの番号しかないとき（静岡県・千葉県・埼玉県）は、名前付きグループ dataset と、
 *   「データセットの番号 → 自治体コード」の対応表（datasetCodes）を持たせる。表にない番号と自治体は受け付けない。
 * - permanentIdPattern：本番の恒久 ID の形。ID 承認の前は null（＝本番の ID はすべて拒否）
 * - allowTestIds：FAKE-TEST-<6桁>-<12桁16進> を通すか（試験の設定だけ true）
 */
public final class MunicipalImportPolicy {
    public static final Pattern FAKE_TEST_ID = Pattern.compile("^FAKE-TEST-(?<code>[0-9]{6})-[0-9a-f]{12}$");
    public static final Pattern MUNICIPALITY_CODE = Pattern.compile("^[0-9]{6}$");
    public static final Pattern FACILITY_CATEGORY =
            Pattern.compile("^(station|commercial|convenience|park|public|medical|hotel_tourism|other)?$");

    /**
     * 出典ごとの決まり。codePrefix は自治体コードの頭。
     * urlPattern には、code（自治体コード）か dataset（データセットの番号）のどちらか1つの名前付きグループを入れられる。
     * - code があるとき：その値が自治体コードと同じであること。
     * - dataset があるとき：datasetCodes の、その番号の自治体コードと同じであること（番号は1つの自治体だけに結ぶ）。
     * - どちらもないとき：codePrefix が6桁（1つの自治体）であること。
     */
    public record SourceRule(String codePrefix, Pattern urlPattern, Map<String, String> datasetCodes) {
        public SourceRule {
            if (codePrefix == null || !codePrefix.matches("^[0-9]{2,6}$")) {
                throw new IllegalArgumentException("codePrefix は数字2〜6桁");
            }
            if (urlPattern == null) throw new IllegalArgumentException("urlPattern が要る");
            datasetCodes = datasetCodes == null ? Map.of() : Map.copyOf(datasetCodes);
            boolean byCode = urlPattern.pattern().contains("(?<code>");
            boolean byDataset = urlPattern.pattern().contains("(?<dataset>");
            if (byCode && byDataset) throw new IllegalArgumentException("code と dataset は、どちらか1つにする");
            if (byDataset != !datasetCodes.isEmpty()) {
                throw new IllegalArgumentException("dataset と対応表（datasetCodes）は、両方そろえる");
            }
            for (Map.Entry<String, String> e : datasetCodes.entrySet()) {
                if (e.getKey().isBlank() || !MUNICIPALITY_CODE.matcher(e.getValue()).matches()
                        || !e.getValue().startsWith(codePrefix)) {
                    throw new IllegalArgumentException("対応表の値が不正: " + e.getKey());
                }
            }
            if (!byCode && !byDataset && codePrefix.length() != 6) {
                throw new IllegalArgumentException("sourceUrl の形に code がないときは、codePrefix を6桁にする");
            }
        }

        public SourceRule(String codePrefix, Pattern urlPattern) {
            this(codePrefix, urlPattern, Map.of());
        }

        /** この出典で受け付ける自治体か（対応表があるときは、表にある自治体だけ）。 */
        public boolean acceptsCode(String code) {
            return code != null && code.startsWith(codePrefix)
                    && (datasetCodes.isEmpty() || datasetCodes.containsValue(code));
        }

        /** sourceUrl がこの出典の、当該自治体の URL か。 */
        public boolean urlMatches(String sourceUrl, String code) {
            if (sourceUrl == null || code == null) return false;
            java.util.regex.Matcher m = urlPattern.matcher(sourceUrl);
            if (!m.matches()) return false;
            if (!datasetCodes.isEmpty()) return code.equals(datasetCodes.get(m.group("dataset")));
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

    /**
     * 静岡県オープンデータカタログの市町の公衆トイレ一覧（CC BY 4.0、著作権者は静岡県と各市町）。第81工程の案。
     * URL にはデータセットの番号しかないので、番号と自治体コードの対応表で、1つの出典から多くの市町を受け付ける。
     * 市町を足すときは、この表に1行足す（表にない一覧・市町は断る）。
     */
    public static final String SHIZUOKA_SOURCE_KEY = "shizuoka_opendata";
    public static final SourceRule SHIZUOKA_RULE = new SourceRule("22",
            Pattern.compile("^https://opendata\\.pref\\.shizuoka\\.jp/dataset/(?<dataset>(?:fuji-)?[0-9]{1,6})\\.html$"),
            Map.ofEntries(
                    Map.entry("12493", "221007"),   // 静岡市
                    Map.entry("9155", "222038"),   // 沼津市
                    Map.entry("10770", "222062"),   // 三島市
                    Map.entry("9573", "222089"),   // 伊東市
                    Map.entry("10911", "222127"),   // 焼津市
                    Map.entry("9776", "222135"),   // 掛川市
                    Map.entry("10239", "222143"),   // 藤枝市
                    Map.entry("9490", "222151"),   // 御殿場市
                    Map.entry("9500", "222194"),   // 下田市
                    Map.entry("10922", "222208"),   // 裾野市
                    Map.entry("12251", "222216"),   // 湖西市
                    Map.entry("12973", "222224"),   // 伊豆市
                    Map.entry("8706", "222232"),   // 御前崎市
                    Map.entry("11012", "222241"),   // 菊川市
                    Map.entry("fuji-1027", "222259"),   // 伊豆の国市
                    Map.entry("9850", "222267"),   // 牧之原市
                    Map.entry("8079", "223069"),   // 西伊豆町
                    Map.entry("10228", "223255"),   // 函南町
                    Map.entry("9619", "223425"),   // 長泉町
                    Map.entry("8299", "223441"),   // 小山町
                    Map.entry("12665", "224618")   // 森町
            ));

    /** 千葉県オープンデータサイトの市町の公衆トイレ一覧（公共データ利用規約 第1.0版）。第82工程の案。形は静岡県と同じ（番号 → 自治体コードの対応表）。 */
    public static final String CHIBA_SOURCE_KEY = "chiba_opendata";
    public static final SourceRule CHIBA_RULE = new SourceRule("12",
            Pattern.compile("^https://opendata\\.pref\\.chiba\\.lg\\.jp/datasets/(?<dataset>[0-9]{1,6})$"),
            Map.ofEntries(
                    Map.entry("2419", "122025"),   // 銚子市
                    Map.entry("3050", "122050"),   // 館山市
                    Map.entry("3469", "122203"),   // 流山市
                    Map.entry("3754", "122271"),   // 浦安市
                    Map.entry("3898", "122351"),   // 匝瑳市
                    Map.entry("4046", "123293"),   // 栄町
                    Map.entry("4053", "123471")   // 多古町
            ));

    /** 埼玉県オープンデータポータルサイトの市町の公衆トイレ一覧（公共データ利用規約 第1.0版）。第82工程の案。形は静岡県と同じ（番号 → 自治体コードの対応表）。 */
    public static final String SAITAMA_SOURCE_KEY = "saitama_opendata";
    public static final SourceRule SAITAMA_RULE = new SourceRule("11",
            Pattern.compile("^https://opendata\\.pref\\.saitama\\.lg\\.jp/datasets/(?<dataset>[0-9]{1,6})$"),
            Map.ofEntries(
                    Map.entry("14", "112011"),   // 川越市
                    Map.entry("1480", "112119"),   // 本庄市
                    Map.entry("3055", "112143"),   // 春日部市
                    Map.entry("1004", "112151"),   // 狭山市
                    Map.entry("1081", "112178"),   // 鴻巣市
                    Map.entry("153", "112194"),   // 上尾市
                    Map.entry("531", "112224"),   // 越谷市
                    Map.entry("885", "112291"),   // 和光市
                    Map.entry("203", "112305"),   // 新座市
                    Map.entry("2530", "112399")   // 坂戸市
            ));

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
