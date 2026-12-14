package com.njoytrip.domain.attraction;

import org.springframework.http.HttpStatus;

import com.njoytrip.domain.common.DomainErrorCode;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum AttractionDomainErrorCode implements DomainErrorCode {
	
	COORDINATE_INVALID(HttpStatus.BAD_REQUEST, "DA006", "유효하지 않은 좌표입니다.");

	private final HttpStatus status;
	private final String code;
	private final String message;
}
