package com.njoytrip.domain.member.exception;

import org.springframework.http.HttpStatus;

import com.njoytrip.domain.common.DomainErrorCode;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum MemberDomainErrorCode implements DomainErrorCode {

	MEMBER_NICKNAME_INVALID(HttpStatus.BAD_REQUEST, "DM001", "닉네임은 2~20자이며, 한글, 영문, 숫자, 공백, 밑줄(_), 하이픈(-)만 사용할 수 있습니다."),
	MEMBER_STATUS_INVALID(HttpStatus.CONFLICT, "DM002", "현재 회원 상태에서는 요청을 처리할 수 없습니다."),
	MEMBER_PROVIDER_ID_INVALID(HttpStatus.BAD_REQUEST, "M006", "providerId는 공백이 아닌 1~255자여야 합니다.");

	private final HttpStatus status;
	private final String code;
	private final String message;
}
