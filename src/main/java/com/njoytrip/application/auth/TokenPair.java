package com.njoytrip.application.auth;

import static java.util.Objects.*;

import java.time.Instant;
import java.util.UUID;

import com.njoytrip.application.auth.required.TokenManager;

public record TokenPair(
	String accessToken,
	String refreshToken
) {

	public TokenPair {
		requireNonNull(accessToken);
		requireNonNull(refreshToken);
	}

	public static TokenPair issue(
		UUID loginId,
		Long memberId,
		Instant accessExpiresAt,
		Instant refreshExpiresAt,
		TokenManager tokenManager
	) {

		return new TokenPair(
			tokenManager.issueAccessToken(loginId, memberId, accessExpiresAt),
			tokenManager.issueRefreshToken(loginId, memberId, refreshExpiresAt)
		);
	}
}
