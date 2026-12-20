package com.njoytrip.application.chat;

import org.springframework.http.HttpStatus;

import com.njoytrip.application.common.ErrorCode;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum ChatErrorCode implements ErrorCode {

	MESSAGE_NOT_FOUND(HttpStatus.NOT_FOUND, "CHAT002", "메시지를 찾을 수 없습니다."),
	MESSAGE_IN_PROGRESS(HttpStatus.CONFLICT, "CHAT003", "이전 질문의 답변을 생성 중입니다."),
	CHAT_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "CHAT004", "챗봇을 사용할 수 없습니다.");

	private final HttpStatus status;
	private final String code;
	private final String message;
}
