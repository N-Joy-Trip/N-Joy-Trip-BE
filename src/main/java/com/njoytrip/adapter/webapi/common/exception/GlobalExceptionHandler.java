package com.njoytrip.adapter.webapi.common.exception;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import com.njoytrip.adapter.webapi.common.exception.dto.ErrorResponse;
import com.njoytrip.application.common.BusinessException;
import com.njoytrip.application.common.CommonErrorCode;
import com.njoytrip.application.common.ErrorCode;
import com.njoytrip.domain.common.DomainErrorCode;
import com.njoytrip.domain.common.DomainException;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	@ExceptionHandler(BusinessException.class)
	public ResponseEntity<ErrorResponse> handleBusinessError(BusinessException e) {
		return respond(e.getErrorCode());
	}

	@ExceptionHandler(DomainException.class)
	public ResponseEntity<ErrorResponse> handleDomainError(DomainException e) {
		DomainErrorCode code = e.getErrorCode();

		return ResponseEntity.status(code.getStatus())
			.body(new ErrorResponse(code.getCode(), code.getMessage()));
	}

	@Override
	protected @Nullable ResponseEntity<Object> handleExceptionInternal(
		@NonNull Exception e, @Nullable Object body, @NonNull HttpHeaders headers,
		HttpStatusCode status, @NonNull WebRequest request
	) {
		ErrorResponse response;
		if (status.is5xxServerError()) {
			response = ErrorResponse.from(CommonErrorCode.INTERNAL_SERVER_ERROR);
		} else {
			response = switch (status.value()) {
				case 400 -> ErrorResponse.from(CommonErrorCode.INVALID_REQUEST);
				case 404 -> new ErrorResponse("HTTP_404", "요청한 경로 또는 리소스를 찾을 수 없습니다.");
				case 405 -> new ErrorResponse("HTTP_405", "지원하지 않는 HTTP 메서드입니다.");
				case 415 -> new ErrorResponse("HTTP_415", "지원하지 않는 요청 콘텐츠 타입입니다.");
				default -> new ErrorResponse("HTTP_" + status.value(), "요청을 처리할 수 없습니다.");
			};
		}

		// 부모가 결정한 HTTP 상태와 Allow 등의 응답 헤더를 유지한다.
		return super.handleExceptionInternal(e, response, headers, status, request);
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<ErrorResponse> handleUnexpected(Exception e) {
		return respond(CommonErrorCode.INTERNAL_SERVER_ERROR);
	}

	private ResponseEntity<ErrorResponse> respond(ErrorCode code) {
		return ResponseEntity
			.status(code.getStatus())
			.contentType(MediaType.APPLICATION_JSON)
			.body(ErrorResponse.from(code));
	}
}
