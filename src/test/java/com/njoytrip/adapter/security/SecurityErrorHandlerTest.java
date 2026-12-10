package com.njoytrip.adapter.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;

import tools.jackson.databind.ObjectMapper;

class SecurityErrorHandlerTest {

	private final SecurityErrorHandler handler = new SecurityErrorHandler(new ObjectMapper());
	private final MockHttpServletRequest request = new MockHttpServletRequest();
	private final MockHttpServletResponse response = new MockHttpServletResponse();

	@Test
	void authenticationFailure() throws Exception {
		handler.commence(request, response, new BadCredentialsException("invalid"));

		assertThat(response.getStatus()).isEqualTo(401);
		assertThat(response.getContentAsString()).contains("S001", "인증이 실패하였습니다.");
	}

	@Test
	void accessDenied() throws Exception {
		handler.handle(request, response, new AccessDeniedException("denied"));

		assertThat(response.getStatus()).isEqualTo(403);
		assertThat(response.getContentAsString()).contains("S002", "접근권한이 없습니다.");
	}
}
