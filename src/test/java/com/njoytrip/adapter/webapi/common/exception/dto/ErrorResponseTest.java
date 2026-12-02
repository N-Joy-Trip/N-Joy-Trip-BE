package com.njoytrip.adapter.webapi.common.exception.dto;

import static org.assertj.core.api.Assertions.*;
import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

import com.njoytrip.application.common.ErrorCode;
import com.njoytrip.application.member.MemberErrorCode;

class ErrorResponseTest {

	@Test
	void from() {
		ErrorCode errorCode = MemberErrorCode.MEMBER_NOT_FOUND;

		ErrorResponse response = ErrorResponse.from(errorCode);

		assertThat(response.code()).isEqualTo(errorCode.getCode());
		assertThat(response.message()).isEqualTo(errorCode.getMessage());
	}
}