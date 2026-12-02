package com.njoytrip.domain.common;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public class DomainException extends RuntimeException {
	private final DomainErrorCode errorCode;
	
}
