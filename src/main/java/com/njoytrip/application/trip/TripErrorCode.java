package com.njoytrip.application.trip;

import com.njoytrip.application.common.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum TripErrorCode implements ErrorCode {
    TRIP_NOT_FOUND(HttpStatus.NOT_FOUND, "TRIP001", "여행 일정을 찾을 수 없습니다."),
    TRIP_PLACE_NOT_FOUND(HttpStatus.NOT_FOUND, "TRIP002", "일정에 등록된 관광지를 찾을 수 없습니다."),
    INVALID_PLACE_POSITION(HttpStatus.BAD_REQUEST, "TRIP003", "이동할 위치를 확인해 주세요."),
    TRIP_PROPOSAL_NOT_FOUND(HttpStatus.NOT_FOUND, "TRIP004", "여행 일정 제안을 찾을 수 없습니다."),
    TRIP_PROPOSAL_STALE(HttpStatus.CONFLICT, "TRIP005", "여행 일정이 바뀌었습니다. 일정 제안을 다시 요청해 주세요."),
    TRIP_PROPOSAL_UNAVAILABLE(HttpStatus.CONFLICT, "TRIP006", "관광지의 방문 가능 시간을 다시 확인해 주세요.");

    private final HttpStatus status;
    private final String code;
    private final String message;
}
