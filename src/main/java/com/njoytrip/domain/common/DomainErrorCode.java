package com.njoytrip.domain.common;

import org.springframework.http.HttpStatus;

public interface DomainErrorCode {

	HttpStatus getStatus();

	String getCode();

	String getMessage();
}
