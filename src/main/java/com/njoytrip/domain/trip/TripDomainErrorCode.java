package com.njoytrip.domain.trip;

import com.njoytrip.domain.common.DomainErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum TripDomainErrorCode implements DomainErrorCode {
    TRIP_TITLE_INVALID(HttpStatus.BAD_REQUEST, "DT001", "여행 제목은 1~100자여야 합니다."),
    TRIP_DATES_INVALID(HttpStatus.BAD_REQUEST, "DT002", "여행 시작일과 종료일을 올바르게 입력해 주세요.");

    private final HttpStatus status;
    private final String code;
    private final String message;
}