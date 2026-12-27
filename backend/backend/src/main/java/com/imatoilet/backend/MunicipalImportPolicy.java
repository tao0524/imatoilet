package com.imatoilet.backend;

import java.util.Map;
import java.util.regex.Pattern;

/**
 * 自治体用の取り込みの決まり。
 * - maxItems：1回の上限（500。負荷試験のあとで見直す。分割送信はしない）
 * - sourceKeyPrefectures：sourceKey → 全国地方公共団体コードの頭2桁（岐阜＝21）
 * - datasetUrlPattern：sourceUrl の形。名前付きグループ code が自治体コードと一致すること
 * - permanentIdPattern：本番の恒久 ID の形。ID 承認の前は null（＝本番の ID はすべて拒否）
 * - allowTestIds：FAKE-TEST-<6桁>-<12桁16進> を通すか（試験の設定だけ true）
 */
public final class MunicipalImportPolicy {
    public static final Pattern FAKE_TEST_ID = Pattern.compile("^FAKE-TEST-(?<code>[0-9]{6})-[0-9a-f]{12}$");
    public static final Pattern MUNICIPALITY_CODE = Pattern.compile("^[0-9]{6}$");
    public static final Pattern FACILITY_CATEGORY =
            Pattern.compile("^(station|commercial|convenience|park|public|medical|hotel_tourism|other)?$");

    private final int maxItems;
    private final Map<String, String> sourceKeyPrefectures;
    private final Pattern datasetUrlPattern;
    private final Pattern permanentIdPattern;
    private final boolean allowTestIds;
    /** 受付期限は「いま」から何秒先までか（1800 秒＝承認の最長と同じ）。 */
    public static final long MAX_NOT_AFTER_AHEAD_SECONDS = 1800;

    public MunicipalImportPolicy(int maxItems, Map<String, String> sourceKeyPrefectures,
                                 Pattern datasetUrlPattern, Pattern permanentIdPattern,
                                 boolean allowTestIds) {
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
}
