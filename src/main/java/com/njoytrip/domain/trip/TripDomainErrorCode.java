package com.njoytrip.domain.trip;

import com.njoytrip.domain.common.DomainErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum TripDomainErrorCode implements DomainErrorCode {
    TRIP_TITLE_INVALID(HttpStatus.BAD_REQUEST, "DT001", "여행 제목은 1~100자여야 합니다."),
    TRIP_DATES_INVALID(HttpStatus.BAD_REQUEST, "DT002", "여행 시작일과 종료일을 올바르게 입력해 주세요."),
    TRIP_PLACE_ORDER_INVALID(HttpStatus.BAD_REQUEST, "DT003", "방문 순서는 1이상이어야 합니다."),
    TRIP_PLACE_DATE_INVALID(HttpStatus.BAD_REQUEST,"DT004","방문 날짜는 여행 기간에 포함되어야 합니다."),
    TRIP_MEMO_ALREADY_EXISTS(HttpStatus.CONFLICT,"DT005","이미 메모가 존재합니다."),
    TRIP_MEMO_INVALID(HttpStatus.BAD_REQUEST,"DT006","메모는 2,000자 이하여야 하며 null일 수 없습니다."),
    TRIP_MEMO_NOT_FOUND(HttpStatus.NOT_FOUND,"DT007","메모를 찾을 수 없습니다.");


    private final HttpStatus status;
    private final String code;
    private final String message;
}