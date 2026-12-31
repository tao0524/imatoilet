package com.imatoilet.backend;

import com.imatoilet.backend.dto.MunicipalImportResponseDto;

/** 保存の途中の外部 ID の一意性違反。実行時例外なので、同じトランザクションの行は全部巻き戻る。 */
public class MunicipalImportConflictException extends RuntimeException {
    private static final long serialVersionUID = 1L;
    private final transient MunicipalImportResponseDto response;

    public MunicipalImportConflictException(MunicipalImportResponseDto response, Throwable cause) {
        super("同じ外部IDが他の処理で登録された可能性があります（変更なし）", cause);
        this.response = response;
    }

    public MunicipalImportResponseDto getResponse() { return response; }
}
