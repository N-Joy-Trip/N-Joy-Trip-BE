package com.njoytrip.adapter.webapi.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.njoytrip.application.auth.TokenPair;
import com.njoytrip.application.auth.provider.TokenLifeCycle;

import jakarta.servlet.http.Cookie;
@ExtendWith(MockitoExtension.class)
class TokenApiTest {

	@Mock
	private TokenLifeCycle tokenLifeCycle;

	@InjectMocks
	private TokenApi tokenApi;

	@BeforeEach
	void setUp() {
		ReflectionTestUtils.setField(tokenApi, "refreshTtl", Duration.ofDays(14));
		ReflectionTestUtils.setField(tokenApi, "accessTtl", Duration.ofMinutes(30));
	}

	@Test
	void reissue() {
		given(tokenLifeCycle.reissue("old-access", "old-refresh"))
			.willReturn(new TokenPair("new-access", "new-refresh"));

		ResponseEntity<Void> response = tokenApi.reissue("old-access", "old-refresh");

		assertThat(response.getHeaders().get(HttpHeaders.SET_COOKIE))
			.anySatisfy(cookie -> assertThat(cookie)
				.contains("accessToken=new-access", "HttpOnly", "Secure", "SameSite=Strict", "Path=/"))
			.anySatisfy(cookie -> assertThat(cookie)
				.contains("refreshToken=new-refresh", "HttpOnly", "Secure", "SameSite=Strict", "Path=/api/auth"));
		assertThat(response.getHeaders().getFirst(HttpHeaders.AUTHORIZATION)).isNull();
	}

	@Test
	void reissueRejectsBlankCookie() throws Exception {
		MockMvcBuilders.standaloneSetup(tokenApi).build()
			.perform(post("/api/auth/reissue")
				.cookie(new Cookie("refreshToken", " ")))
			.andExpect(status().isBadRequest());
	}
}
