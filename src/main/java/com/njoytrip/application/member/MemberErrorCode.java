package com.njoytrip.application.member;

import org.springframework.http.HttpStatus;

import com.njoytrip.application.common.ErrorCode;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum MemberErrorCode implements ErrorCode {
	MEMBER_NOT_FOUND(HttpStatus.NOT_FOUND, "M001", "회원을 찾을 수 없습니다."),
	MEMBER_NICKNAME_ALREADY_EXISTS(HttpStatus.CONFLICT, "M002", "이미 존재하는 닉네임입니다."),
	MEMBER_NICKNAME_UNCHANGED(HttpStatus.BAD_REQUEST, "M003", "현재 닉네임과 동일합니다."),
	MEMBER_NICKNAME_INVALID(HttpStatus.BAD_REQUEST, "M004", "닉네임은 2~20자이며, 한글, 영문, 숫자, 공백, 밑줄(_), 하이픈(-)만 사용할 수 있습니다."),
	MEMBER_STATE_INVALID(HttpStatus.CONFLICT, "M005", "현재 회원 상태에서는 요청을 처리할 수 없습니다.");
	
	private final HttpStatus status;
	private final String code;
	private final String message;
}
