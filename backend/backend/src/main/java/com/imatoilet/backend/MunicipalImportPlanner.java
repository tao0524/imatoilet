package com.imatoilet.backend;

import com.imatoilet.backend.dto.MunicipalImportItemDto;
import com.imatoilet.backend.dto.MunicipalImportItemResultDto;
import com.imatoilet.backend.dto.MunicipalImportStatus;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * 計画。判定は既存 ExternalToiletImportService の buildPlan と同じ：
 * 外部 ID が登録済みなら ALREADY_IMPORTED、既存または同じ要求の先の行と 50m 以内なら NEARBY_CONFLICT
 * （allowNearbyDistinct のときを除く）、それ以外は READY。
 * 違いは「1行でも READY でなければ、全部を保存しない」こと（allReady で判断する）。
 */
public final class MunicipalImportPlanner {
    static final double NEARBY_LIMIT_METERS = 50.0;
    private static final double EARTH_RADIUS_METERS = 6_371_000.0;

    /** 既存の行を読むだけの入口（Spring では ToiletRepository で実装する）。 */
    public interface ExistingToilets {
        Optional<Long> findIdByIdentity(String sourceKey, String sourceExternalId);
        /** 緯度経度の箱の中の行。各要素は {id, lat, lng}。 */
        List<double[]> findInBox(double minLat, double maxLat, double minLng, double maxLng);
    }

    public record Plan(List<MunicipalImportItemResultDto> results, List<Integer> readyIndexes) {
        public boolean allReady() {
            return results.stream().allMatch(r -> r.getStatus() == MunicipalImportStatus.READY);
        }
    }

    private MunicipalImportPlanner() {}

    public static Plan plan(List<MunicipalImportItemDto> items, ExistingToilets existing) {
        List<MunicipalImportItemResultDto> results = new ArrayList<>();
        List<Integer> ready = new ArrayList<>();
        for (int index = 0; index < items.size(); index++) {
            MunicipalImportItemDto item = items.get(index);
            Optional<Long> already = existing.findIdByIdentity(item.getSourceKey(), item.getSourceExternalId());
            if (already.isPresent()) {
                results.add(new MunicipalImportItemResultDto(index, item.getSourceKey(), item.getSourceExternalId(),
                        MunicipalImportStatus.ALREADY_IMPORTED, already.get(), null, "同じ外部IDは既に取り込み済みです"));
                continue;
            }
            Long nearId = null;
            Double nearDistance = null;
            double latDelta = NEARBY_LIMIT_METERS / 111_320.0;
            double cos = Math.cos(Math.toRadians(item.getLat()));
            double lngDelta = Math.abs(cos) < 1.0e-12 ? 180.0
                    : Math.min(180.0, NEARBY_LIMIT_METERS / (111_320.0 * Math.abs(cos)));
            for (double[] row : existing.findInBox(item.getLat() - latDelta, item.getLat() + latDelta,
                    item.getLng() - lngDelta, item.getLng() + lngDelta)) {
                double d = distanceMeters(item.getLat(), item.getLng(), row[1], row[2]);
                if (d <= NEARBY_LIMIT_METERS && (nearDistance == null || d < nearDistance)) {
                    nearId = (long) row[0];
                    nearDistance = d;
                }
            }
            for (Integer plannedIndex : ready) {
                MunicipalImportItemDto planned = items.get(plannedIndex);
                double d = distanceMeters(item.getLat(), item.getLng(), planned.getLat(), planned.getLng());
                if (d <= NEARBY_LIMIT_METERS && (nearDistance == null || d < nearDistance)) {
                    nearId = null;
                    nearDistance = d;
                }
            }
            if (nearDistance != null && !item.isAllowNearbyDistinct()) {
                results.add(new MunicipalImportItemResultDto(index, item.getSourceKey(), item.getSourceExternalId(),
                        MunicipalImportStatus.NEARBY_CONFLICT, nearId, nearDistance, "50m以内に別のトイレが存在します"));
                continue;
            }
            results.add(new MunicipalImportItemResultDto(index, item.getSourceKey(), item.getSourceExternalId(),
                    MunicipalImportStatus.READY, null, nearDistance, "登録可能です"));
            ready.add(index);
        }
        return new Plan(results, ready);
    }

    /** 1行でも READY でないとき、READY の行を NOT_ATTEMPTED に変える（何も保存しないことを応答で示す）。 */
    public static void markNotAttempted(Plan plan) {
        for (MunicipalImportItemResultDto r : plan.results()) {
            if (r.getStatus() == MunicipalImportStatus.READY) {
                r.setStatus(MunicipalImportStatus.NOT_ATTEMPTED);
                r.setMessage("同じ要求の別の行が登録できないため、登録しませんでした");
            }
        }
    }

    static double distanceMeters(double lat1, double lng1, double lat2, double lng2) {
        double dLat = Math.toRadians(lat2 - lat1);
        double dLng = Math.toRadians(lng2 - lng1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLng / 2) * Math.sin(dLng / 2);
        return EARTH_RADIUS_METERS * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a));
    }
}
