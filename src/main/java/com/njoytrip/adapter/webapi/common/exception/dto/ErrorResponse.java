package com.njoytrip.adapter.webapi.common.exception.dto;

import com.njoytrip.application.common.ErrorCode;

public record ErrorResponse(
	String code,
	String message
) {
	public static ErrorResponse from(ErrorCode errorCode) {
		return new ErrorResponse(
			errorCode.getCode(),
			errorCode.getMessage()
		);
	}
}
