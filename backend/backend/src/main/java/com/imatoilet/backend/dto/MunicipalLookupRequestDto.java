package com.imatoilet.backend.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/** 読むだけの照会（応答が分からなかったときに、再送せずに確かめる）。 */
public class MunicipalLookupRequestDto {
    private String municipalityCode;
    private String sourceKey;
    private List<String> sourceExternalIds;
    private final Set<String> unknownFields = new TreeSet<>();

    @JsonAnySetter
    public void captureUnknown(String key, Object value) {
        unknownFields.add(key);
    }

    public Set<String> getUnknownFields() { return unknownFields; }
    public String getMunicipalityCode() { return municipalityCode; }
    public void setMunicipalityCode(String v) { municipalityCode = v; }
    public String getSourceKey() { return sourceKey; }
    public void setSourceKey(String v) { sourceKey = v; }
    public List<String> getSourceExternalIds() { return sourceExternalIds; }
    public void setSourceExternalIds(List<String> v) { sourceExternalIds = v; }
}
