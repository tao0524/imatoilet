package com.imatoilet.backend.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * 自治体用の取り込みの1行。
 * 未知の項目は @JsonAnySetter で集め、検証で 400 にする（黙って捨てない）。
 * 清潔度は受け付けない（保存は常に null）。
 */
public class MunicipalImportItemDto {
    private String name;
    private Double lat;
    private Double lng;
    private String address;
    private String description;
    private String usageConditions;
    private Boolean publicUse;
    private String facilityCategory;
    private String source;
    private String sourceUrl;
    private LocalDate lastVerified;
    private String sourceKey;
    private String sourceExternalId;
    private boolean allowNearbyDistinct;
    private String nearbyDistinctReason;
    private List<String> equipment;
    private final Set<String> unknownFields = new TreeSet<>();

    @JsonAnySetter
    public void captureUnknown(String key, Object value) {
        unknownFields.add(key);
    }

    public Set<String> getUnknownFields() { return unknownFields; }
    public String getName() { return name; }
    public void setName(String v) { name = v; }
    public Double getLat() { return lat; }
    public void setLat(Double v) { lat = v; }
    public Double getLng() { return lng; }
    public void setLng(Double v) { lng = v; }
    public String getAddress() { return address; }
    public void setAddress(String v) { address = v; }
    public String getDescription() { return description; }
    public void setDescription(String v) { description = v; }
    public String getUsageConditions() { return usageConditions; }
    public void setUsageConditions(String v) { usageConditions = v; }
    public Boolean getPublicUse() { return publicUse; }
    public void setPublicUse(Boolean v) { publicUse = v; }
    public String getFacilityCategory() { return facilityCategory; }
    public void setFacilityCategory(String v) { facilityCategory = v; }
    public String getSource() { return source; }
    public void setSource(String v) { source = v; }
    public String getSourceUrl() { return sourceUrl; }
    public void setSourceUrl(String v) { sourceUrl = v; }
    public LocalDate getLastVerified() { return lastVerified; }
    public void setLastVerified(LocalDate v) { lastVerified = v; }
    public String getSourceKey() { return sourceKey; }
    public void setSourceKey(String v) { sourceKey = v; }
    public String getSourceExternalId() { return sourceExternalId; }
    public void setSourceExternalId(String v) { sourceExternalId = v; }
    public boolean isAllowNearbyDistinct() { return allowNearbyDistinct; }
    public void setAllowNearbyDistinct(boolean v) { allowNearbyDistinct = v; }
    public String getNearbyDistinctReason() { return nearbyDistinctReason; }
    public void setNearbyDistinctReason(String v) { nearbyDistinctReason = v; }
    public List<String> getEquipment() { return equipment; }
    public void setEquipment(List<String> v) { equipment = v; }
}
