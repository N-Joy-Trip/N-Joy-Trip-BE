package com.njoytrip.application.attraction;

import org.springframework.http.HttpStatus;

import com.njoytrip.application.common.ErrorCode;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum AttractionErrorCode implements ErrorCode {
	ATTRACTION_NOT_FOUND(HttpStatus.NOT_FOUND, "A001", "관광지를 찾을 수 없습니다."),
	ATTRACTION_CONTENT_ID_BAD_REQUEST(HttpStatus.BAD_REQUEST, "A002", "관광지 API 아이디가 중복됩니다."),
	ATTRACTION_TYPE_UNSUPPORTED(HttpStatus.BAD_REQUEST, "A003", "현재 지원하지 않는 관광지 유형입니다.");

	private final HttpStatus status;
	private final String code;
	private final String message;
}
