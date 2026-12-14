package com.njoytrip.application.trip;

import com.njoytrip.application.common.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum TripErrorCode implements ErrorCode {
    TRIP_NOT_FOUND(HttpStatus.NOT_FOUND, "TRIP001", "여행 일정을 찾을 수 없습니다.");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
