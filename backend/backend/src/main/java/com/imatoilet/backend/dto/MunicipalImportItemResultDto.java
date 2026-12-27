package com.imatoilet.backend.dto;

/** 項目名は既存の ExternalImportItemResultDto（inputIndex など）にそろえる。 */
public class MunicipalImportItemResultDto {
    private final int inputIndex;
    private final String sourceKey;
    private final String sourceExternalId;
    private MunicipalImportStatus status;
    private Long toiletId;
    private Double distanceMeters;
    private String message;

    public MunicipalImportItemResultDto(int inputIndex, String sourceKey, String sourceExternalId,
                                        MunicipalImportStatus status, Long toiletId,
                                        Double distanceMeters, String message) {
        this.inputIndex = inputIndex;
        this.sourceKey = sourceKey;
        this.sourceExternalId = sourceExternalId;
        this.status = status;
        this.toiletId = toiletId;
        this.distanceMeters = distanceMeters;
        this.message = message;
    }

    public int getInputIndex() { return inputIndex; }
    public String getSourceKey() { return sourceKey; }
    public String getSourceExternalId() { return sourceExternalId; }
    public MunicipalImportStatus getStatus() { return status; }
    public void setStatus(MunicipalImportStatus v) { status = v; }
    public Long getToiletId() { return toiletId; }
    public void setToiletId(Long v) { toiletId = v; }
    public Double getDistanceMeters() { return distanceMeters; }
    public String getMessage() { return message; }
    public void setMessage(String v) { message = v; }
}
