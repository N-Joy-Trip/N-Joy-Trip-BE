package com.njoytrip.application.fileupload;

import org.springframework.http.HttpStatus;

import com.njoytrip.application.common.ErrorCode;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum PresignedErrorCode implements ErrorCode {

	PRESIGNED_KEY_NOT_FOUND(HttpStatus.NOT_FOUND, "PK001", "Presigned Object Key를 찾을 수 없습니다."),
	UPLOAD_CONTENT_TYPE_UNSUPPORTED(HttpStatus.BAD_REQUEST, "PKD001", "지원하지 않는 파일 형식입니다."),
	UPLOAD_FILE_SIZE_INVALID(HttpStatus.BAD_REQUEST, "PKD002", "파일 크기가 허용 범위를 벗어났습니다.");

	private final HttpStatus status;
	private final String code;
	private final String message;
}
