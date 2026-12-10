package com.njoytrip.application.auth;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.BDDMockito.*;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.njoytrip.application.auth.required.TokenEncoder;

@ExtendWith(MockitoExtension.class)
class RefreshTokenTest {

	@Mock
	private TokenEncoder tokenEncoder;

	@Test
	void issue() {
		UUID loginId = UUID.randomUUID();
		Instant expiresAt = Instant.now().plusSeconds(3600);
		given(tokenEncoder.encode("raw-token")).willReturn("hashed-token");

		RefreshToken refreshToken = RefreshToken.issue(
			loginId, 1L, expiresAt, "raw-token", tokenEncoder
		);

		assertThat(refreshToken.loginId()).isEqualTo(loginId);
		assertThat(refreshToken.memberId()).isEqualTo(1L);
		assertThat(refreshToken.expiresAt()).isEqualTo(expiresAt);
		assertThat(refreshToken.tokenHash()).isEqualTo("hashed-token");
		then(tokenEncoder).should().encode("raw-token");
	}

	@ParameterizedTest
	@ValueSource(booleans = {true, false})
	void matchesToken(boolean expected) {
		RefreshToken refreshToken = new RefreshToken(
			UUID.randomUUID(), 1L, Instant.now().plusSeconds(3600), "hashed-token"
		);
		given(tokenEncoder.matches("raw-token", "hashed-token")).willReturn(expected);

		boolean matched = refreshToken.matchesToken("raw-token", tokenEncoder);

		assertThat(matched).isEqualTo(expected);
	}

}