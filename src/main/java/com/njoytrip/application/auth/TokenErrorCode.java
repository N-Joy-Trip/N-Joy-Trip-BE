package com.njoytrip.application.auth;

import org.springframework.http.HttpStatus;

import com.njoytrip.application.common.ErrorCode;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum TokenErrorCode implements ErrorCode {
	TOKEN_UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "T001", "토큰이 유효하지 않습니다. 다시 로그인해 주세요.");

	private final HttpStatus status;
	private final String code;
	private final String message;
}
