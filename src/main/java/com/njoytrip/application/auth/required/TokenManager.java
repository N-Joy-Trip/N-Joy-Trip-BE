package com.njoytrip.application.auth.required;

import java.time.Instant;
import java.util.UUID;

import com.njoytrip.application.auth.TokenClaims;

public interface TokenManager {

	String issueAccessToken(UUID loginId, Long memberId, Instant expiresAt);

	String issueRefreshToken(UUID loginId, Long memberId, Instant expiresAt);

	TokenClaims verifyAccessToken(String token);

	TokenClaims verifyRefreshToken(String token);
}
