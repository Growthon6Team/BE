package com.growthon.shimpyogi.global.error;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ErrorCode {
    INVALID_REQUEST(HttpStatus.BAD_REQUEST, "INVALID_REQUEST", "요청 형식이 올바르지 않습니다."),
    INVALID_IMAGE_FILE(HttpStatus.BAD_REQUEST, "INVALID_IMAGE_FILE", "지원하지 않는 이미지 형식이거나 용량(10MB)을 초과했습니다."),
    ROUTE_NOT_FOUND(HttpStatus.NOT_FOUND, "ROUTE_NOT_FOUND", "경로를 찾지 못했어요. 목적지를 바꿔서 다시 검색해 주세요."),
    OCR_TEXT_NOT_FOUND(HttpStatus.UNPROCESSABLE_ENTITY, "OCR_TEXT_NOT_FOUND", "글자를 읽지 못했어요. 종이가 잘 보이게 다시 찍어 주세요."),
    EXTERNAL_API_ERROR(HttpStatus.BAD_GATEWAY, "EXTERNAL_API_ERROR", "외부 지도·인식 서버와 연결이 원활하지 않습니다. 잠시 후 다시 시도해 주세요.");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
