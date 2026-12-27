package com.imatoilet.backend.dto;

/** 既存の ExternalImportStatus は変えず、別に持つ（NOT_ATTEMPTED を足すため）。 */
public enum MunicipalImportStatus {
    READY,
    ALREADY_IMPORTED,
    NEARBY_CONFLICT,
    NOT_ATTEMPTED,
    INSERTED
}
