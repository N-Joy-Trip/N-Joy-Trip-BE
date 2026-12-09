package com.njoytrip.application.auth;

import static java.util.Objects.*;

import java.time.Instant;
import java.util.UUID;

import com.njoytrip.application.auth.required.TokenEncoder;

public record RefreshToken(
	UUID loginId,
	Long memberId,
	Instant expiresAt, // 전세계 시간 기준을 맞추기 위해 사용
	String tokenHash
) {

	public RefreshToken {
		requireNonNull(loginId);
		requireNonNull(memberId);
		requireNonNull(expiresAt);
		requireNonNull(tokenHash);
	}

	public static RefreshToken issue(
		UUID loginId, Long memberId, Instant expiresAt,
		String token, TokenEncoder tokenEncoder
	) {
		requireNonNull(token);
		requireNonNull(tokenEncoder);
		return new RefreshToken(
			loginId, memberId, expiresAt, tokenEncoder.encode(token)
		);
	}

	public boolean matchesToken(String token, TokenEncoder tokenEncoder) {
		return tokenEncoder.matches(token, tokenHash);
	}

}
