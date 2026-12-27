package com.imatoilet.backend;

import com.imatoilet.backend.dto.MunicipalImportItemDto;
import com.imatoilet.backend.dto.MunicipalImportItemResultDto;
import com.imatoilet.backend.dto.MunicipalImportRequestDto;
import com.imatoilet.backend.dto.MunicipalImportResponseDto;
import com.imatoilet.backend.dto.MunicipalImportStatus;
import com.imatoilet.backend.dto.MunicipalLookupRequestDto;
import com.imatoilet.backend.dto.MunicipalLookupResponseDto;
import jakarta.persistence.EntityManager;
import org.hibernate.Session;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * 自治体用の取り込み。既存の ExternalToiletImportService・ToiletService は変えない。
 * 1回の要求＝1自治体の全件を、1つのトランザクションで「全部か無か」で処理する。
 */
@Service
public class MunicipalToiletImportService {
    /** ExternalToiletImportService L25 と同じ値。2つの口を同じロックで直列にする（既存ファイルは変えないので値を写す）。 */
    static final long EXTERNAL_IMPORT_ADVISORY_LOCK_KEY = 4_963_841_769_001L;
    private static final String EXTERNAL_IDENTITY_INDEX = "uq_toilet_external_identity";

    private final ToiletRepository toiletRepository;
    private final EquipmentRepository equipmentRepository;
    private final EntityManager entityManager;
    private final MunicipalImportPolicy policy;
    private final Clock clock;

    public MunicipalToiletImportService(ToiletRepository toiletRepository,
                                        EquipmentRepository equipmentRepository,
                                        EntityManager entityManager,
                                        MunicipalImportPolicy policy,
                                        Clock clock) {
        this.toiletRepository = toiletRepository;
        this.equipmentRepository = equipmentRepository;
        this.entityManager = entityManager;
        this.policy = policy;
        this.clock = clock;
    }

    /** v2：受付期限を過ぎていれば、何も保存せず 409 EXPIRED_NO_CHANGES にする。 */
    private void requireBeforeDeadline(Instant notAfter, MunicipalImportRequestDto request, String payloadSha256) {
        if (clock.instant().isAfter(notAfter)) {
            throw new MunicipalImportRejectedException(response("EXPIRED_NO_CHANGES", request, payloadSha256, 0, List.of()));
        }
    }

    // v3：隔離レベルを設定ファイル（未受領）に頼らず、この取り込みだけ READ COMMITTED に固定する
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public MunicipalImportResponseDto importMunicipal(MunicipalImportRequestDto request, String payloadSha256) {
        Instant notAfter = MunicipalImportValidator.validate(request, policy, clock.instant());
        acquireDatabaseImportLockWhenSupported();
        // ロックを取ったあとで期限と計画を確かめる（Read Committed では、ここから後の SELECT は直前の確定を見る）
        requireBeforeDeadline(notAfter, request, payloadSha256);
        List<MunicipalImportItemDto> items = request.getToilets();
        MunicipalImportPlanner.Plan plan = MunicipalImportPlanner.plan(items, existingToilets());
        if (!plan.allReady()) {
            MunicipalImportPlanner.markNotAttempted(plan);
            throw new MunicipalImportRejectedException(response("REJECTED_NO_CHANGES", request, payloadSha256, 0,
                    plan.results()));
        }
        if (request.isDryRun()) {
            return response("DRY_RUN_ALL_READY", request, payloadSha256, 0, plan.results());
        }
        requireBeforeDeadline(notAfter, request, payloadSha256);
        try {
            for (Integer index : plan.readyIndexes()) {
                MunicipalImportItemDto item = items.get(index);
                Toilet saved = toiletRepository.save(toEntity(item));
                Set<EquipmentType> types = new LinkedHashSet<>();
                if (item.getEquipment() != null) {
                    item.getEquipment().forEach(v -> types.add(EquipmentType.valueOf(v)));
                }
                if (!types.isEmpty()) {
                    equipmentRepository.saveAll(types.stream().map(t -> new Equipment(saved, t)).toList());
                }
                MunicipalImportItemResultDto r = plan.results().get(index);
                r.setStatus(MunicipalImportStatus.INSERTED);
                r.setToiletId(saved.getId());
                r.setMessage("登録しました");
            }
            toiletRepository.flush();
            equipmentRepository.flush();
            // 確定（commit）の直前にもう一度。過ぎていれば実行時例外で全部巻き戻る
            requireBeforeDeadline(notAfter, request, payloadSha256);
        } catch (DataIntegrityViolationException ex) {
            if (isExternalIdentityConflict(ex)) {
                throw new MunicipalImportConflictException(
                        response("IDENTITY_CONFLICT_NO_CHANGES", request, payloadSha256, 0, List.of()), ex);
            }
            throw ex;
        }
        return response("COMMITTED", request, payloadSha256, plan.readyIndexes().size(), plan.results());
    }

    /** 読むだけ。取り込みと同じロックを取ってから読むので、処理中の取り込みの終わりを待つ。 */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public MunicipalLookupResponseDto lookup(MunicipalLookupRequestDto request) {
        if (request == null || !request.getUnknownFields().isEmpty()) {
            throw new IllegalArgumentException("照会の要求が不正です");
        }
        String code = request.getMunicipalityCode();
        if (code == null || !MunicipalImportPolicy.MUNICIPALITY_CODE.matcher(code).matches()) {
            throw new IllegalArgumentException("municipalityCode は6桁で指定してください");
        }
        String prefecture = policy.sourceKeyPrefectures().get(request.getSourceKey());
        if (prefecture == null || !code.startsWith(prefecture)) {
            throw new IllegalArgumentException("sourceKey が自治体用の許可一覧にないか、県が一致しません");
        }
        List<String> ids = request.getSourceExternalIds();
        if (ids == null || ids.isEmpty() || ids.size() > policy.maxItems() || new HashSet<>(ids).size() != ids.size()) {
            throw new IllegalArgumentException("sourceExternalIds が不正です");
        }
        acquireDatabaseImportLockWhenSupported();
        List<MunicipalLookupResponseDto.Entry> entries = new ArrayList<>();
        int present = 0;
        for (String id : ids) {
            Optional<Toilet> found = toiletRepository.findBySourceKeyAndSourceExternalId(request.getSourceKey(), id);
            if (found.isPresent()) present++;
            // v2：行の中身も返す。自動化は「送る前に無かった・中身が同じ・全件そろう」で自分の登録かを決める
            entries.add(found.map(MunicipalLookupResponseDto.Entry::of)
                    .orElseGet(() -> MunicipalLookupResponseDto.Entry.absent(id)));
        }
        return new MunicipalLookupResponseDto(code, request.getSourceKey(), ids.size(), present, entries);
    }

    private MunicipalImportPlanner.ExistingToilets existingToilets() {
        return new MunicipalImportPlanner.ExistingToilets() {
            @Override
            public Optional<Long> findIdByIdentity(String sourceKey, String sourceExternalId) {
                return toiletRepository.findBySourceKeyAndSourceExternalId(sourceKey, sourceExternalId).map(Toilet::getId);
            }

            @Override
            public List<double[]> findInBox(double minLat, double maxLat, double minLng, double maxLng) {
                return toiletRepository.findByLatBetweenAndLngBetween(minLat, maxLat, minLng, maxLng).stream()
                        .map(t -> new double[]{t.getId(), t.getLat(), t.getLng()})
                        .toList();
            }
        };
    }

    private static Toilet toEntity(MunicipalImportItemDto item) {
        Toilet toilet = new Toilet();
        toilet.setName(item.getName() == null || item.getName().isBlank() ? "公衆トイレ" : item.getName());
        toilet.setLat(item.getLat());
        toilet.setLng(item.getLng());
        toilet.setAddress(item.getAddress());
        toilet.setDescription(item.getDescription());
        toilet.setUsageConditions(item.getUsageConditions());
        toilet.setPublicUse(item.getPublicUse());
        toilet.setFacilityCategory(item.getFacilityCategory());
        toilet.setSource(item.getSource());
        toilet.setSourceUrl(item.getSourceUrl());
        toilet.setSourceKey(item.getSourceKey());
        toilet.setSourceExternalId(item.getSourceExternalId());
        toilet.setLastVerified(item.getLastVerified());
        toilet.setCleanliness(null);
        return toilet;
    }

    private static MunicipalImportResponseDto response(String outcome, MunicipalImportRequestDto request,
                                                       String payloadSha256, int inserted,
                                                       List<MunicipalImportItemResultDto> results) {
        return new MunicipalImportResponseDto(outcome, request.isDryRun(), request.getMunicipalityCode(),
                payloadSha256, request.getExpectedCount(), inserted, results);
    }

    private void acquireDatabaseImportLockWhenSupported() {
        entityManager.unwrap(Session.class).doWork(connection -> {
            if (!"PostgreSQL".equals(connection.getMetaData().getDatabaseProductName())) {
                return;
            }
            try (var statement = connection.prepareStatement("SELECT pg_advisory_xact_lock(?)")) {
                statement.setLong(1, EXTERNAL_IMPORT_ADVISORY_LOCK_KEY);
                statement.execute();
            }
        });
    }

    static boolean isExternalIdentityConflict(Throwable throwable) {
        Throwable current = throwable;
        while (current != null) {
            if (current instanceof org.hibernate.exception.ConstraintViolationException violation
                    && EXTERNAL_IDENTITY_INDEX.equals(violation.getConstraintName())) {
                return true;
            }
            if (current instanceof org.postgresql.util.PSQLException psql
                    && "23505".equals(psql.getSQLState())
                    && psql.getServerErrorMessage() != null
                    && EXTERNAL_IDENTITY_INDEX.equals(psql.getServerErrorMessage().getConstraint())) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }
}
