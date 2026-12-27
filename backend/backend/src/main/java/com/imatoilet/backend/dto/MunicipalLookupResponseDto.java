package com.imatoilet.backend.dto;

import com.imatoilet.backend.Toilet;

import java.util.List;

public class MunicipalLookupResponseDto {
    /** 照会の1行。無いときは toiletId 以下が null。lastVerified は ISO-8601 の日付の文字列。 */
    public static class Entry {
        private final String sourceExternalId;
        private final Long toiletId;
        private final String name, address, description, usageConditions, facilityCategory, source, sourceUrl,
                sourceKey, lastVerified;
        private final Double lat, lng;
        private final Boolean publicUse;
        private final Integer cleanliness;
        private final List<String> equipment;

        private Entry(String sourceExternalId, Toilet t) {
            this.sourceExternalId = sourceExternalId;
            this.toiletId = t == null ? null : t.getId();
            this.name = t == null ? null : t.getName();
            this.lat = t == null ? null : t.getLat();
            this.lng = t == null ? null : t.getLng();
            this.address = t == null ? null : t.getAddress();
            this.description = t == null ? null : t.getDescription();
            this.usageConditions = t == null ? null : t.getUsageConditions();
            this.publicUse = t == null ? null : t.getPublicUse();
            this.facilityCategory = t == null ? null : t.getFacilityCategory();
            this.source = t == null ? null : t.getSource();
            this.sourceUrl = t == null ? null : t.getSourceUrl();
            this.sourceKey = t == null ? null : t.getSourceKey();
            this.lastVerified = t == null || t.getLastVerified() == null ? null : t.getLastVerified().toString();
            this.cleanliness = t == null ? null : t.getCleanliness();
            this.equipment = t == null ? null : List.copyOf(t.getEquipmentNames());
        }

        public static Entry of(Toilet t) { return new Entry(t.getSourceExternalId(), t); }
        public static Entry absent(String sourceExternalId) { return new Entry(sourceExternalId, null); }

        public String getSourceExternalId() { return sourceExternalId; }
        public Long getToiletId() { return toiletId; }
        public String getName() { return name; }
        public Double getLat() { return lat; }
        public Double getLng() { return lng; }
        public String getAddress() { return address; }
        public String getDescription() { return description; }
        public String getUsageConditions() { return usageConditions; }
        public Boolean getPublicUse() { return publicUse; }
        public String getFacilityCategory() { return facilityCategory; }
        public String getSource() { return source; }
        public String getSourceUrl() { return sourceUrl; }
        public String getSourceKey() { return sourceKey; }
        public String getLastVerified() { return lastVerified; }
        public Integer getCleanliness() { return cleanliness; }
        public List<String> getEquipment() { return equipment; }
    }

    private final String municipalityCode;
    private final String sourceKey;
    private final int requestedCount;
    private final int presentCount;
    private final List<Entry> entries;

    public MunicipalLookupResponseDto(String municipalityCode, String sourceKey, int requestedCount,
                                      int presentCount, List<Entry> entries) {
        this.municipalityCode = municipalityCode;
        this.sourceKey = sourceKey;
        this.requestedCount = requestedCount;
        this.presentCount = presentCount;
        this.entries = entries;
    }

    public String getMunicipalityCode() { return municipalityCode; }
    public String getSourceKey() { return sourceKey; }
    public int getRequestedCount() { return requestedCount; }
    public int getPresentCount() { return presentCount; }
    public List<Entry> getEntries() { return entries; }
}
