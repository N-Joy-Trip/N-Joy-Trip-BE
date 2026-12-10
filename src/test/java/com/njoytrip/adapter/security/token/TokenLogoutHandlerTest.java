package com.njoytrip.adapter.security.token;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import com.njoytrip.adapter.security.SecurityErrorHandler;
import com.njoytrip.application.auth.TokenErrorCode;
import com.njoytrip.application.auth.provider.TokenLifeCycle;
import com.njoytrip.application.common.BusinessException;

import jakarta.servlet.http.Cookie;
import tools.jackson.databind.ObjectMapper;

class TokenLogoutHandlerTest {

	private final TokenLifeCycle tokenLifeCycle = mock(TokenLifeCycle.class);
	private final TokenLogoutHandler handler = new TokenLogoutHandler(
		tokenLifeCycle, new SecurityErrorHandler(new ObjectMapper()));

	@Test
	void logout() throws Exception {
		MockHttpServletRequest request = request();
		MockHttpServletResponse response = new MockHttpServletResponse();

		handler.onLogoutSuccess(request, response, null);

		then(tokenLifeCycle).should().logout("access", "refresh");
		assertThat(response.getStatus()).isEqualTo(204);
		assertThat(response.getHeaders("Set-Cookie"))
			.anySatisfy(cookie -> assertThat(cookie)
				.contains("accessToken=", "Max-Age=0", "Path=/", "HttpOnly", "Secure", "SameSite=Strict"))
			.anySatisfy(cookie -> assertThat(cookie)
				.contains("refreshToken=", "Max-Age=0", "Path=/api/auth", "HttpOnly", "Secure", "SameSite=Strict"));
	}

	@Test
	void missingAccess() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.setCookies(new Cookie("refreshToken", "refresh"));
		MockHttpServletResponse response = new MockHttpServletResponse();

		handler.onLogoutSuccess(request, response, null);

		then(tokenLifeCycle).should().logout(null, "refresh");
		assertThat(response.getStatus()).isEqualTo(204);
	}

	@Test
	void invalidRefresh() throws Exception {
		MockHttpServletRequest request = request();
		MockHttpServletResponse response = new MockHttpServletResponse();
		doThrow(new BusinessException(TokenErrorCode.TOKEN_UNAUTHORIZED))
			.when(tokenLifeCycle).logout("access", "refresh");

		handler.onLogoutSuccess(request, response, null);

		assertThat(response.getStatus()).isEqualTo(401);
		assertThat(response.getHeader("Set-Cookie")).isNull();
	}

	@Test
	void redisFailure() throws Exception {
		MockHttpServletRequest request = request();
		MockHttpServletResponse response = new MockHttpServletResponse();
		doThrow(new IllegalStateException("Redis unavailable"))
			.when(tokenLifeCycle).logout("access", "refresh");

		handler.onLogoutSuccess(request, response, null);

		assertThat(response.getStatus()).isEqualTo(500);
		assertThat(response.getHeader("Set-Cookie")).isNull();
	}

	@Test
	void missingRefresh() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest();
		MockHttpServletResponse response = new MockHttpServletResponse();
		doThrow(new BusinessException(TokenErrorCode.TOKEN_UNAUTHORIZED))
			.when(tokenLifeCycle).logout(null, null);

		handler.onLogoutSuccess(request, response, null);

		then(tokenLifeCycle).should().logout(null, null);
		assertThat(response.getStatus()).isEqualTo(401);
	}

	private MockHttpServletRequest request() {
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.setCookies(new Cookie("accessToken", "access"), new Cookie("refreshToken", "refresh"));
		return request;
	}
}
