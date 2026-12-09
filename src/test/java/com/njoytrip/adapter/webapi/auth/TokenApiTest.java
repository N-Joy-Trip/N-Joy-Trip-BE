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
	}

	@Test
	void reissue() {
		given(tokenLifeCycle.reissue("old-refresh"))
			.willReturn(new TokenPair("new-access", "new-refresh"));

		ResponseEntity<Void> response = tokenApi.reissue("old-refresh");

		assertThat(response.getHeaders().getFirst(HttpHeaders.AUTHORIZATION))
			.isEqualTo("Bearer new-access");
		assertThat(response.getHeaders().getFirst(HttpHeaders.SET_COOKIE))
			.contains("refreshToken=new-refresh", "HttpOnly", "Secure", "SameSite=Lax");
	}

	@Test
	void reissueRejectsBlankCookie() throws Exception {
		MockMvcBuilders.standaloneSetup(tokenApi).build()
			.perform(post("/api/auth/tokens/reissue")
				.cookie(new Cookie("refreshToken", " ")))
			.andExpect(status().isBadRequest());
	}
}
