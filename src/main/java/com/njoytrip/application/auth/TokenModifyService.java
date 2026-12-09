package com.njoytrip.application.auth;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.njoytrip.application.auth.provider.TokenFinder;
import com.njoytrip.application.auth.provider.TokenLifeCycle;
import com.njoytrip.application.auth.required.BlackListRepository;
import com.njoytrip.application.auth.required.RefreshTokenRepository;
import com.njoytrip.application.auth.required.TokenEncoder;
import com.njoytrip.application.auth.required.TokenManager;
import com.njoytrip.application.common.BusinessException;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class TokenModifyService implements TokenLifeCycle {

	@Value("${auth.token.access-ttl}")
	private Duration accessTtl;

	@Value("${auth.token.refresh-ttl}")
	private Duration refreshTtl;

	private final RefreshTokenRepository refreshTokenRepository;
	private final BlackListRepository blackListRepository;
	private final TokenEncoder tokenEncoder;
	private final TokenManager tokenManager;
	private final TokenFinder tokenFinder;

	@Override
	public TokenPair issue(Long memberId) {
		UUID loginId = UUID.randomUUID();
		Instant now = Instant.now();
		Instant accessExpiresAt = now.plus(accessTtl);
		Instant refreshExpiresAt = now.plus(refreshTtl);

		TokenPair tokenPair = TokenPair.issue(
			loginId, memberId, accessExpiresAt, refreshExpiresAt, tokenManager);

		refreshTokenRepository.save(RefreshToken.issue(
			loginId, memberId, refreshExpiresAt, tokenPair.refreshToken(), tokenEncoder
		));

		return tokenPair;
	}

	@Override
	public void logout(String accessToken, String refreshToken) {
		TokenClaims accessClaims = tokenFinder.verifyAccessToken(accessToken);
		TokenClaims refreshClaims = tokenFinder.verifyRefreshToken(refreshToken);
		validateSameLogin(accessClaims, refreshClaims);

		blacklistUntil(accessClaims.tokenId(), accessClaims.expiresAt());
		blacklistUntil(refreshClaims.tokenId(), refreshClaims.expiresAt());
		refreshTokenRepository.deleteByLoginId(refreshClaims.loginId());
	}

	private void validateSameLogin(TokenClaims accessClaims, TokenClaims refreshClaims) {
		if (!accessClaims.loginId().equals(refreshClaims.loginId())
			|| !accessClaims.memberId().equals(refreshClaims.memberId())) {
			throw new BusinessException(TokenErrorCode.TOKEN_UNAUTHORIZED);
		}
	}

	private void blacklistUntil(UUID tokenId, Instant expiresAt) {
		Duration remaining = Duration.between(Instant.now(), expiresAt);
		if (remaining.isPositive()) {
			blackListRepository.save(tokenId, remaining);
		}
	}
}
