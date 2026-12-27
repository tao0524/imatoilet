package com.imatoilet.backend.dto;

import java.util.List;

/**
 * 応答の契約。outcome は次のどれか。
 * COMMITTED（200）／DRY_RUN_ALL_READY（200）／REJECTED_NO_CHANGES（409）／IDENTITY_CONFLICT_NO_CHANGES（409）。
 */
public class MunicipalImportResponseDto {
    private final String outcome;
    private final boolean dryRun;
    private final String municipalityCode;
    private final String payloadSha256;
    private final int expectedCount;
    private final int insertedCount;
    private final List<MunicipalImportItemResultDto> results;

    public MunicipalImportResponseDto(String outcome, boolean dryRun, String municipalityCode,
                                      String payloadSha256, int expectedCount, int insertedCount,
                                      List<MunicipalImportItemResultDto> results) {
        this.outcome = outcome;
        this.dryRun = dryRun;
        this.municipalityCode = municipalityCode;
        this.payloadSha256 = payloadSha256;
        this.expectedCount = expectedCount;
        this.insertedCount = insertedCount;
        this.results = results;
    }

    public String getOutcome() { return outcome; }
    public boolean isDryRun() { return dryRun; }
    public String getMunicipalityCode() { return municipalityCode; }
    public String getPayloadSha256() { return payloadSha256; }
    public int getExpectedCount() { return expectedCount; }
    public int getInsertedCount() { return insertedCount; }
    public List<MunicipalImportItemResultDto> getResults() { return results; }
}
