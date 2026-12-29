package com.imatoilet.backend;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.imatoilet.backend.dto.MunicipalImportItemDto;
import com.imatoilet.backend.dto.MunicipalImportStatus;
import com.imatoilet.backend.dto.MunicipalLookupRequestDto;
import jakarta.persistence.EntityManager;
import org.hibernate.Session;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.jpa.repository.Query;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class MunicipalStageOneOfflineTest {
    private final ToiletRepository toilets = mock(ToiletRepository.class);
    private final EquipmentRepository equipment = mock(EquipmentRepository.class);
    private final EntityManager entityManager = mock(EntityManager.class);
    private final MunicipalToiletImportService service = new MunicipalToiletImportService(
            toilets, equipment, entityManager, MunicipalImportPolicy.provisionalDefault(true),
            Clock.fixed(Instant.parse("2026-12-27T00:00:00Z"), ZoneOffset.UTC));
    private final MunicipalImportController controller = new MunicipalImportController(service, new ObjectMapper());

    private static byte[] body(String dryRunField) {
        return ("""
                {"municipalityCode":"212032","expectedCount":1,"notAfter":"2026-12-27T00:10:00Z",%s
                 "toilets":[{"lat":36,"lng":137,"sourceKey":"gifu_opendata",
                 "sourceExternalId":"FAKE-TEST-212032-000000000001",
                 "sourceUrl":"https://gifu-opendata.pref.gifu.lg.jp/dataset/c212032-016"}]}
                """.formatted(dryRunField)).getBytes(StandardCharsets.UTF_8);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "\"dryRun\":null,", "\"dryRun\":\"false\",", "\"dryRun\":1,"})
    void invalidDryRunNeverTouchesPersistence(String field) {
        byte[] body = body(field);
        assertThatThrownBy(() -> controller.importMunicipal(MunicipalImportValidator.sha256Hex(body), body))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(toilets, equipment, entityManager);
    }

    @Test
    void explicitDryRunReadsOnly() {
        when(entityManager.unwrap(Session.class)).thenReturn(mock(Session.class));
        byte[] body = body("\"dryRun\":true,");
        var result = controller.importMunicipal(MunicipalImportValidator.sha256Hex(body), body);
        assertThat(result.getBody().getOutcome()).isEqualTo("DRY_RUN_ALL_READY");
        verify(toilets).findBySourceKeyAndSourceExternalId(anyString(), anyString());
        verify(toilets).findByLatBetweenAndLngBetween(anyDouble(), anyDouble(), anyDouble(), anyDouble());
        verifyNoMoreInteractions(toilets);
        verifyNoInteractions(equipment);
    }

    @Test
    void explicitFalseUsesWritePath() {
        when(entityManager.unwrap(Session.class)).thenReturn(mock(Session.class));
        when(toilets.save(any(Toilet.class))).thenAnswer(call -> call.getArgument(0));
        byte[] body = body("\"dryRun\":false,");
        assertThat(controller.importMunicipal(MunicipalImportValidator.sha256Hex(body), body)
                .getBody().getOutcome()).isEqualTo("COMMITTED");
        verify(toilets).save(any(Toilet.class));
    }

    @Test
    void lookupRejectsInvalidAndOutOfMunicipalityIdsBeforeAnyDatabaseWork() {
        for (String value : Arrays.asList(null, "", " ", "x".repeat(256), "invalid",
                "FAKE-TEST-212024-000000000001")) {
            var request = lookupRequest("gifu_opendata", Arrays.asList("FAKE-TEST-212032-000000000001", value));
            assertThatThrownBy(() -> service.lookup(request)).isInstanceOf(IllegalArgumentException.class);
        }
        assertThatThrownBy(() -> service.lookup(lookupRequest(null, List.of("FAKE-TEST-212032-000000000001"))))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(toilets, equipment, entityManager);
    }

    @Test
    void lookupReadsOnlyTheValidatedIdentity() {
        when(entityManager.unwrap(Session.class)).thenReturn(mock(Session.class));
        String id = "FAKE-TEST-212032-000000000001";
        assertThat(service.lookup(lookupRequest("gifu_opendata", List.of(id))).getPresentCount()).isZero();
        verify(toilets).findBySourceKeyAndSourceExternalId("gifu_opendata", id);
        verifyNoMoreInteractions(toilets);
        verifyNoInteractions(equipment);
    }

    private static MunicipalLookupRequestDto lookupRequest(String key, List<String> ids) {
        var request = new MunicipalLookupRequestDto();
        request.setMunicipalityCode("212032");
        request.setSourceKey(key);
        request.setSourceExternalIds(ids);
        return request;
    }

    @Test
    void geographicDistanceBoundaryIsIncludedInTheRepositorySearch() {
        var candidate = item(0, 0, false);
        for (double distance : new double[]{49.99, 50.0, 50.01}) {
            double delta = Math.toDegrees(distance / 6_371_000.0);
            for (double[] location : List.of(new double[]{delta, 0}, new double[]{0, delta})) {
                var plan = MunicipalImportPlanner.plan(List.of(candidate), existingAt(location[0], location[1]));
                assertThat(plan.results().getFirst().getStatus()).isEqualTo(distance <= 50
                        ? MunicipalImportStatus.NEARBY_CONFLICT : MunicipalImportStatus.READY);
            }
        }
        assertThat(MunicipalImportPlanner.plan(List.of(item(0, 179.9999, false)),
                existingAt(0, -179.9999)).allReady()).isFalse();
        assertThat(MunicipalImportPlanner.plan(List.of(item(89.99995, 0, false)),
                existingAt(89.99995, 175)).allReady()).isFalse();
    }

    @Test
    void sameBatchExceptionIsSymmetricButExistingRowStillNeedsItsOwnException() {
        var a = item(36.0, 137, true);
        var b = item(36.0001, 137, false);
        var empty = existingAt(0, 0);
        for (var pair : List.of(List.of(a, b), List.of(b, a))) {
            assertThat(MunicipalImportPlanner.plan(pair, empty).allReady()).isTrue();
            assertThat(MunicipalImportPlanner.plan(pair, existingAt(36.00012, 137)).allReady()).isFalse();
        }
        a.setAllowNearbyDistinct(false);
        for (var pair : List.of(List.of(a, b), List.of(b, a))) {
            assertThat(MunicipalImportPlanner.plan(pair, empty).results())
                    .allMatch(row -> row.getStatus() == MunicipalImportStatus.NEARBY_CONFLICT);
        }
    }

    @Test
    void allRepositorySearchesAndExplicitCountsUseTheSameReadOnlyFilter() {
        var queries = Arrays.stream(ToiletRepository.class.getDeclaredMethods())
                .map(method -> method.getAnnotation(Query.class)).filter(q -> q != null)
                .filter(q -> q.value().contains(":minCleanliness")).toList();
        assertThat(queries).hasSize(3).allSatisfy(q -> {
            assertThat(q.value()).contains(ToiletRepository.CLEANLINESS_FILTER);
            if (q.nativeQuery()) assertThat(q.countQuery()).contains(ToiletRepository.CLEANLINESS_FILTER);
        });
        assertThat(ToiletRepository.CLEANLINESS_FILTER)
                .contains("CASE WHEN t.cleanliness BETWEEN 1 AND 5 THEN t.cleanliness ELSE 3 END");
    }

    private static MunicipalImportItemDto item(double lat, double lng, boolean distinct) {
        var item = new MunicipalImportItemDto();
        item.setLat(lat);
        item.setLng(lng);
        item.setAllowNearbyDistinct(distinct);
        item.setNearbyDistinctReason(distinct ? "別施設を確認済み" : null);
        return item;
    }

    private static MunicipalImportPlanner.ExistingToilets existingAt(double lat, double lng) {
        return new MunicipalImportPlanner.ExistingToilets() {
            public Optional<Long> findIdByIdentity(String key, String id) { return Optional.empty(); }
            public List<double[]> findInBox(double minLat, double maxLat, double minLng, double maxLng) {
                return minLat <= lat && lat <= maxLat && minLng <= lng && lng <= maxLng
                        ? List.of(new double[]{1, lat, lng}) : List.of();
            }
        };
    }
}
