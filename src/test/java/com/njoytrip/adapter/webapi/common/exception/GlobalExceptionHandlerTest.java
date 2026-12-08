package com.njoytrip.adapter.webapi.common.exception;

import static org.assertj.core.api.Assertions.*;

import java.util.Set;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.context.request.WebRequest;

import com.njoytrip.adapter.webapi.common.exception.dto.ErrorResponse;
import com.njoytrip.application.common.BusinessException;
import com.njoytrip.application.common.ErrorCode;
import com.njoytrip.application.member.MemberErrorCode;
import com.njoytrip.domain.common.DomainException;
import com.njoytrip.domain.member.exception.MemberDomainErrorCode;

class GlobalExceptionHandlerTest {

	final GlobalExceptionHandler handler = new GlobalExceptionHandler();
	final WebRequest request = new ServletWebRequest(new MockHttpServletRequest());

	@Test
	void handleBusinessException() {
		ErrorCode code = MemberErrorCode.MEMBER_NOT_FOUND;
		ResponseEntity<ErrorResponse> response = handler.handleBusinessError(new BusinessException(code));

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(response.getBody()).isEqualTo(new ErrorResponse(code.getCode(), code.getMessage()));
	}

	@Test
	void handleInvalidNickname() {
		MemberDomainErrorCode code = MemberDomainErrorCode.MEMBER_NICKNAME_INVALID;
		ResponseEntity<ErrorResponse> response = handler.handleDomainError(new DomainException(code));

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(response.getBody()).isEqualTo(new ErrorResponse(code.getCode(), code.getMessage()));
	}

	@Test
	void handleInvalidMemberStatus() {
		MemberDomainErrorCode code = MemberDomainErrorCode.MEMBER_STATUS_INVALID;
		ResponseEntity<ErrorResponse> response = handler.handleDomainError(new DomainException(code));

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
		assertThat(response.getBody()).isEqualTo(new ErrorResponse(code.getCode(), code.getMessage()));
	}

	@Test
	void handleInvalidProviderId() {
		MemberDomainErrorCode code = MemberDomainErrorCode.MEMBER_PROVIDER_ID_INVALID;
		ResponseEntity<ErrorResponse> response = handler.handleDomainError(new DomainException(code));

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(response.getBody()).isEqualTo(new ErrorResponse(code.getCode(), code.getMessage()));
	}

	@Test
	void handleBadRequest() {
		ResponseEntity<Object> response = handler.handleExceptionInternal(
			new Exception(), null, new HttpHeaders(), HttpStatus.BAD_REQUEST, request);

		assertThat(response).isNotNull();
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
		assertThat(((ErrorResponse)response.getBody()).code()).isEqualTo("C001");
	}

	@Test
	void handleNotFound() {
		ResponseEntity<Object> response = handler.handleExceptionInternal(
			new Exception(), null, new HttpHeaders(), HttpStatus.NOT_FOUND, request);

		assertThat(response).isNotNull();
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
		assertThat(((ErrorResponse)response.getBody()).code()).isEqualTo("HTTP_404");
	}

	@Test
	void handleMethodNotAllowed() {
		ResponseEntity<Object> response = handler.handleExceptionInternal(
			new Exception(), null, new HttpHeaders(), HttpStatus.METHOD_NOT_ALLOWED, request);

		assertThat(response).isNotNull();
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.METHOD_NOT_ALLOWED);
		assertThat(((ErrorResponse)response.getBody()).code()).isEqualTo("HTTP_405");
	}

	@Test
	void handleUnsupportedMediaType() {
		ResponseEntity<Object> response = handler.handleExceptionInternal(
			new Exception(), null, new HttpHeaders(), HttpStatus.UNSUPPORTED_MEDIA_TYPE, request);

		assertThat(response).isNotNull();
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
		assertThat(((ErrorResponse)response.getBody()).code()).isEqualTo("HTTP_415");
	}

	@Test
	void handleOtherClientError() {
		ResponseEntity<Object> response = handler.handleExceptionInternal(
			new Exception(), null, new HttpHeaders(), HttpStatus.valueOf(422), request);

		assertThat(response).isNotNull();
		assertThat(response.getStatusCode().value()).isEqualTo(422);
		assertThat(((ErrorResponse)response.getBody()).code()).isEqualTo("HTTP_422");
	}

	@Test
	void preservesAllowHeader() {
		HttpHeaders headers = new HttpHeaders();
		headers.setAllow(Set.of(HttpMethod.POST));

		ResponseEntity<Object> response = handler.handleExceptionInternal(
			new Exception(), null, headers, HttpStatus.METHOD_NOT_ALLOWED, request);

		assertThat(response).isNotNull();
		assertThat(response.getHeaders().getAllow()).containsExactly(HttpMethod.POST);
	}

	@Test
	void handleMvcServerError() {
		ResponseEntity<Object> response = handler.handleExceptionInternal(
			new Exception("internal details"), null, new HttpHeaders(), HttpStatus.SERVICE_UNAVAILABLE, request);

		assertThat(response).isNotNull();
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
		assertThat(response.getBody()).isEqualTo(new ErrorResponse("C002", "서버 오류가 발생했습니다."));
	}

	@Test
	void handleUnexpectedException() {
		ResponseEntity<ErrorResponse> response = handler.handleUnexpected(new Exception("internal details"));

		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
		assertThat(response.getBody()).isEqualTo(new ErrorResponse("C002", "서버 오류가 발생했습니다."));
	}
}
