package com.njoytrip.application.auth;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.BDDMockito.*;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.njoytrip.application.auth.required.TokenManager;

@ExtendWith(MockitoExtension.class)
class TokenPairTest {

	@Mock
	private TokenManager tokenManager;

	@Test
	void issue() {
		UUID loginId = UUID.randomUUID();
		Long memberId = 1L;
		Instant accessExpiresAt = Instant.now().plusSeconds(1800);
		Instant refreshExpiresAt = Instant.now().plusSeconds(3600);

		given(tokenManager.issueAccessToken(loginId, memberId, accessExpiresAt))
			.willReturn("access");
		given(tokenManager.issueRefreshToken(loginId, memberId, refreshExpiresAt))
			.willReturn("refresh");

		TokenPair result = TokenPair.issue(
			loginId, memberId, accessExpiresAt, refreshExpiresAt, tokenManager
		);

		assertThat(result).isEqualTo(new TokenPair("access", "refresh"));
	}
}
