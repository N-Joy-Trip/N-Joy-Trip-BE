package com.njoytrip.domain.common;

import org.springframework.http.HttpStatus;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum CommonDomainErrorCode implements DomainErrorCode {

	IMAGE_URL_INVALID(HttpStatus.BAD_REQUEST, "CD001", "이미지 저장소 URL이 유효하지 않습니다.");

	private final HttpStatus status;
	private final String code;
	private final String message;
}
