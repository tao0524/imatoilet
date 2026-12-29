package com.imatoilet.backend;

import com.imatoilet.backend.dto.MunicipalImportItemDto;
import com.imatoilet.backend.dto.MunicipalImportRequestDto;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 要求の検証。Spring に頼らない。違反は IllegalArgumentException
 * （既存の GlobalExceptionHandler L94〜106 で 400 になる）。
 * Bean Validation と同じ内容も、ここで明示して確かめる（設定に頼らないため）。
 */
public final class MunicipalImportValidator {
    private static final Pattern SHA256_HEX = Pattern.compile("^[0-9a-f]{64}$");
    private static final Set<String> EQUIPMENT = Set.of("WHEELCHAIR", "DIAPER", "OSTOMATE", "WASHLET",
            "NURSING_ROOM", "BABY_CHAIR", "VISUAL_SUPPORT", "GENDER_SEPARATED", "UNISEX", "FREE", "PAID",
            "OPEN_24H", "PARKING");

    private MunicipalImportValidator() {}

    public static String sha256Hex(byte[] body) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(body));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    /** 要求本文のバイト列の SHA-256 と、ヘッダーで宣言された値が一致すること。 */
    public static String verifyPayloadSha(byte[] rawBody, String declaredSha256) {
        if (declaredSha256 == null || !SHA256_HEX.matcher(declaredSha256).matches()) {
            throw new IllegalArgumentException("X-Payload-Sha256 は小文字16進64桁で指定してください");
        }
        String actual = sha256Hex(rawBody);
        if (!actual.equals(declaredSha256)) {
            throw new IllegalArgumentException("X-Payload-Sha256 が要求本文と一致しません");
        }
        return actual;
    }

    /** v2：受付期限を確かめて返す。期限は今より後、かつ今から MAX_NOT_AFTER_AHEAD_SECONDS 以内。 */
    public static Instant validate(MunicipalImportRequestDto request, MunicipalImportPolicy policy, Instant now) {
        validate(request, policy);
        Instant notAfter;
        try {
            notAfter = request.getNotAfter() == null ? null : Instant.parse(request.getNotAfter());
        } catch (DateTimeParseException ex) {
            notAfter = null;
        }
        if (notAfter == null || !notAfter.isAfter(now)
                || notAfter.isAfter(now.plusSeconds(MunicipalImportPolicy.MAX_NOT_AFTER_AHEAD_SECONDS))) {
            throw new IllegalArgumentException("notAfter が不正です（今より後、30分以内の UTC 時刻）");
        }
        return notAfter;
    }

    public static void validate(MunicipalImportRequestDto request, MunicipalImportPolicy policy) {
        if (request == null) throw new IllegalArgumentException("要求がありません");
        request.requireExplicitDryRun();
        if (!request.getUnknownFields().isEmpty()) {
            throw new IllegalArgumentException("未知の項目: " + String.join(",", request.getUnknownFields()));
        }
        String code = request.getMunicipalityCode();
        if (code == null || !MunicipalImportPolicy.MUNICIPALITY_CODE.matcher(code).matches()) {
            throw new IllegalArgumentException("municipalityCode は6桁で指定してください");
        }
        List<MunicipalImportItemDto> items = request.getToilets();
        if (items == null || items.isEmpty()) throw new IllegalArgumentException("toiletsは1件以上必要です");
        if (items.size() > policy.maxItems()) {
            throw new IllegalArgumentException("toiletsは" + policy.maxItems() + "件以下で指定してください");
        }
        if (request.getExpectedCount() == null || request.getExpectedCount() != items.size()) {
            throw new IllegalArgumentException("expectedCount と件数が一致しません");
        }
        Set<String> identities = new HashSet<>();
        for (int i = 0; i < items.size(); i++) {
            MunicipalImportItemDto item = items.get(i);
            if (item == null) throw new IllegalArgumentException("toilets[" + i + "] が null です");
            validateItem(i, item, code, policy);
            if (!identities.add(item.getSourceKey() + "\u0000" + item.getSourceExternalId())) {
                throw new IllegalArgumentException("同じrequest内でsourceKey + sourceExternalIdは重複できません");
            }
        }
    }

    private static void validateItem(int i, MunicipalImportItemDto item, String code, MunicipalImportPolicy policy) {
        String at = "toilets[" + i + "] ";
        if (!item.getUnknownFields().isEmpty()) {
            throw new IllegalArgumentException(at + "未知の項目: " + String.join(",", item.getUnknownFields()));
        }
        if (item.getLat() == null || item.getLat().isNaN() || item.getLat() < -90 || item.getLat() > 90) {
            throw new IllegalArgumentException(at + "緯度が不正です");
        }
        if (item.getLng() == null || item.getLng().isNaN() || item.getLng() < -180 || item.getLng() > 180) {
            throw new IllegalArgumentException(at + "経度が不正です");
        }
        maxLen(at, "name", item.getName(), 100);
        maxLen(at, "address", item.getAddress(), 200);
        maxLen(at, "description", item.getDescription(), 500);
        // v3：R2 V1__init_schema.sql L13 の usage_conditions VARCHAR(255) に合わせる（Toilet.java には @Size がない）
        maxLen(at, "usageConditions", item.getUsageConditions(), 255);
        maxLen(at, "source", item.getSource(), 100);
        maxLen(at, "sourceUrl", item.getSourceUrl(), 2048);
        maxLen(at, "nearbyDistinctReason", item.getNearbyDistinctReason(), 200);
        if (item.getFacilityCategory() != null
                && !MunicipalImportPolicy.FACILITY_CATEGORY.matcher(item.getFacilityCategory()).matches()) {
            throw new IllegalArgumentException(at + "施設カテゴリの値が不正です");
        }
        if (item.getEquipment() != null) {
            for (String e : item.getEquipment()) {
                if (e == null || !EQUIPMENT.contains(e)) {
                    throw new IllegalArgumentException(at + "equipmentに不明な値が含まれています");
                }
            }
        }
        validateExternalIdentity(item.getSourceKey(), item.getSourceExternalId(), code, policy, at);
        Matcher url = item.getSourceUrl() == null ? null : policy.datasetUrlPattern().matcher(item.getSourceUrl());
        if (url == null || !url.matches() || !code.equals(url.group("code"))) {
            throw new IllegalArgumentException(at + "sourceUrl は当該自治体のデータセットの URL に限ります");
        }
        if (item.isAllowNearbyDistinct()
                && (item.getNearbyDistinctReason() == null || item.getNearbyDistinctReason().isBlank())) {
            throw new IllegalArgumentException(at + "近隣の別施設として登録するには理由が必要です");
        }
    }

    static void validateSourceKey(String sourceKey, String code, MunicipalImportPolicy policy, String at) {
        String prefecture = sourceKey == null ? null : policy.sourceKeyPrefectures().get(sourceKey);
        if (prefecture == null || !code.startsWith(prefecture)) {
            throw new IllegalArgumentException(at + "sourceKey が自治体用の許可一覧にないか、県が一致しません");
        }
    }

    static void validateExternalIdentity(String sourceKey, String ext, String code,
                                         MunicipalImportPolicy policy, String at) {
        validateSourceKey(sourceKey, code, policy, at);
        if (ext == null || ext.isBlank() || ext.length() > 255) {
            throw new IllegalArgumentException(at + "sourceExternalId は必須です");
        }
        Matcher fake = MunicipalImportPolicy.FAKE_TEST_ID.matcher(ext);
        if (fake.matches()) {
            if (!policy.allowTestIds()) throw new IllegalArgumentException(at + "試験用 ID は受け付けません");
            if (!fake.group("code").equals(code)) {
                throw new IllegalArgumentException(at + "試験用 ID の自治体が一致しません");
            }
        } else {
            Matcher permanent = policy.permanentIdPattern() == null ? null : policy.permanentIdPattern().matcher(ext);
            if (permanent == null || !permanent.matches()) {
                throw new IllegalArgumentException(at + "sourceExternalId の形が不正です");
            }
            // 恒久 ID の先頭6桁（名前付きグループ code）は、その要求の自治体コードと同じでなければならない
            if (!code.equals(permanent.group("code"))) {
                throw new IllegalArgumentException(at + "sourceExternalId の自治体が一致しません");
            }
        }
    }

    private static void maxLen(String at, String field, String value, int max) {
        if (value != null && value.length() > max) {
            throw new IllegalArgumentException(at + field + " は" + max + "文字以内で指定してください");
        }
    }

    static byte[] utf8(String s) { return s.getBytes(StandardCharsets.UTF_8); }
}
