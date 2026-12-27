package com.imatoilet.backend;

import com.imatoilet.backend.dto.MunicipalImportResponseDto;

/** 1行でも READY でないときに投げる。実行時例外なので @Transactional は巻き戻す（何も書いていない）。 */
public class MunicipalImportRejectedException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    private final transient MunicipalImportResponseDto response;

    public MunicipalImportRejectedException(MunicipalImportResponseDto response) {
        super("自治体の取り込みを拒否しました（変更なし）");
        this.response = response;
    }

    public MunicipalImportResponseDto getResponse() { return response; }
}
