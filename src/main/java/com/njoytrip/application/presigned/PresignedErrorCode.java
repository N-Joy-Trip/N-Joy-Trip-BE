package com.njoytrip.application.presigned;

import org.springframework.http.HttpStatus;

import com.njoytrip.application.common.ErrorCode;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum PresignedErrorCode implements ErrorCode {

	PRESIGNED_KEY_NOT_FOUND(HttpStatus.NOT_FOUND, "PK001", "Presigned Object Key를 찾을 수 없습니다.");

	private final HttpStatus status;
	private final String code;
	private final String message;
}
