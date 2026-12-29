package com.imatoilet.backend.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonSetter;
import com.fasterxml.jackson.databind.JsonNode;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** 自治体用の取り込みの要求。1回の要求は1自治体の全件。 */
public class MunicipalImportRequestDto {
    private String municipalityCode;
    private Integer expectedCount;
    private Boolean dryRun;
    /** 受付期限（ISO-8601 の UTC 時刻、例 2026-12-21T09:00:00Z）。本文の SHA に含まれ、承認に結びつく（v2）。 */
    private String notAfter;
    private List<MunicipalImportItemDto> toilets;
    private final Set<String> unknownFields = new TreeSet<>();

    @JsonAnySetter
    public void captureUnknown(String key, Object value) {
        unknownFields.add(key);
    }

    public Set<String> getUnknownFields() { return unknownFields; }
    public String getMunicipalityCode() { return municipalityCode; }
    public void setMunicipalityCode(String v) { municipalityCode = v; }
    public Integer getExpectedCount() { return expectedCount; }
    public void setExpectedCount(Integer v) { expectedCount = v; }
    public String getNotAfter() { return notAfter; }
    public void setNotAfter(String v) { notAfter = v; }
    public boolean isDryRun() { return Boolean.TRUE.equals(dryRun); }
    public void requireExplicitDryRun() {
        if (dryRun == null) throw new IllegalArgumentException("dryRun は boolean で指定してください");
    }
    @JsonSetter("dryRun")
    public void setDryRun(JsonNode value) {
        if (value == null || !value.isBoolean()) {
            throw new IllegalArgumentException("dryRun は boolean で指定してください");
        }
        dryRun = value.booleanValue();
    }
    public List<MunicipalImportItemDto> getToilets() { return toilets; }
    public void setToilets(List<MunicipalImportItemDto> v) { toilets = v; }
}
