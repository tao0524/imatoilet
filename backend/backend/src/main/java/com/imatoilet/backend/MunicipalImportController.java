package com.imatoilet.backend;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.imatoilet.backend.dto.MunicipalImportRequestDto;
import com.imatoilet.backend.dto.MunicipalImportResponseDto;
import com.imatoilet.backend.dto.MunicipalLookupRequestDto;
import com.imatoilet.backend.dto.MunicipalLookupResponseDto;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;

/**
 * 自治体用の取り込みの口。既存の AdminController は変えない。
 * 本文はバイト列のまま受け取り、X-Payload-Sha256 と照合してから読む（承認と送る中身を結ぶため）。
 * X-Admin-Token の確認は既存の AdminTokenFilter に頼る（R3：L33〜34 の /api/admin/** と L54〜55 で、
 * POST を含むすべての方法でトークンを要求する。SecurityConfig L52 で認証の前に入る）。
 */
@RestController
@RequestMapping("/api/admin/toilets/import-municipal")
public class MunicipalImportController {
    private final MunicipalToiletImportService service;
    private final ObjectMapper objectMapper;

    public MunicipalImportController(MunicipalToiletImportService service, ObjectMapper objectMapper) {
        this.service = service;
        // v2：同じキーが2回ある本文は拒む（既定の設定に頼らず、この口の読み手だけで有効にする）
        this.objectMapper = objectMapper.copy().enable(JsonParser.Feature.STRICT_DUPLICATE_DETECTION);
    }

    @PostMapping
    public ResponseEntity<MunicipalImportResponseDto> importMunicipal(
            @RequestHeader(value = "X-Payload-Sha256", required = false) String payloadSha256,
            @RequestBody byte[] body) {
        String verified = MunicipalImportValidator.verifyPayloadSha(body, payloadSha256);
        MunicipalImportRequestDto request = read(body, MunicipalImportRequestDto.class);
        return ResponseEntity.ok(service.importMunicipal(request, verified));
    }

    @PostMapping("/lookup")
    public ResponseEntity<MunicipalLookupResponseDto> lookup(@RequestBody byte[] body) {
        return ResponseEntity.ok(service.lookup(read(body, MunicipalLookupRequestDto.class)));
    }

    @ExceptionHandler(MunicipalImportRejectedException.class)
    public ResponseEntity<MunicipalImportResponseDto> rejected(MunicipalImportRejectedException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ex.getResponse());
    }

    @ExceptionHandler(MunicipalImportConflictException.class)
    public ResponseEntity<MunicipalImportResponseDto> conflict(MunicipalImportConflictException ex) {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(ex.getResponse());
    }

    private <T> T read(byte[] body, Class<T> type) {
        try {
            return objectMapper.readValue(body, type);
        } catch (IOException ex) {
            throw new IllegalArgumentException("リクエストデータの形式が不正です");
        }
    }
}
