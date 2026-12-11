package com.njoytrip.application.auth;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.njoytrip.application.auth.provider.TokenFinder;
import com.njoytrip.application.auth.provider.TokenLifeCycle;
import com.njoytrip.application.auth.required.BlackListRepository;
import com.njoytrip.application.auth.required.RefreshTokenRepository;
import com.njoytrip.application.auth.required.TokenEncoder;
import com.njoytrip.application.auth.required.TokenManager;
import com.njoytrip.application.common.BusinessException;
import com.njoytrip.application.member.provider.MemberLifeCycle;
import com.njoytrip.domain.member.Member;
import com.njoytrip.domain.member.OAuthIdentity;
import com.njoytrip.domain.member.enums.Provider;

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
	private final MemberLifeCycle memberLifeCycle;

	@Override
	@Transactional
	public TokenPair completeOnboarding(String providerId, String nickname) {
		Member member = memberLifeCycle.register(new OAuthIdentity(Provider.GOOGLE, providerId), nickname);
		return issue(member.getId());
	}

	@Override
	public TokenPair issue(Long memberId) {
		UUID loginId = UUID.randomUUID();

		Instant refreshExpiresAt = Instant.now().plus(refreshTtl);
		Instant accessExpiresAt = Instant.now().plus(accessTtl);

		TokenPair tokenPair = createTokenPair(loginId, memberId, accessExpiresAt, refreshExpiresAt);
		refreshTokenRepository.save(createRefreshToken(loginId, memberId, refreshExpiresAt, tokenPair));
		return tokenPair;
	}

	@Override
	public TokenPair reissue(String accessToken, String refreshToken) {
		TokenClaims claims = tokenFinder.verifyRefreshToken(refreshToken);
		TokenClaims accessClaims = validAccessClaims(accessToken);
		if (accessClaims != null) {
			validateSameLogin(accessClaims, claims);
		}
		Instant refreshExpiresAt = Instant.now().plus(refreshTtl);
		Instant accessExpiresAt = Instant.now().plus(accessTtl);

		TokenPair tokenPair = createTokenPair(claims.loginId(), claims.memberId(), accessExpiresAt, refreshExpiresAt);

		RefreshToken replacement =
			createRefreshToken(claims.loginId(), claims.memberId(), refreshExpiresAt, tokenPair);

		if (accessClaims != null) {
			blacklistUntil(accessClaims.tokenId(), accessClaims.expiresAt());
		}
		if (!refreshTokenRepository.replaceIfMatches(
			claims.loginId(), tokenEncoder.encode(refreshToken), replacement)) {
			throw new BusinessException(TokenErrorCode.TOKEN_UNAUTHORIZED);
		}
		return tokenPair;
	}
	private TokenPair createTokenPair(
		UUID loginId, Long memberId, Instant accessExpiresAt, Instant refreshExpiresAt
	) {
		return TokenPair.issue(loginId, memberId, accessExpiresAt, refreshExpiresAt, tokenManager);
	}

	private RefreshToken createRefreshToken(
		UUID loginId, Long memberId, Instant expiresAt, TokenPair tokenPair
	) {
		return RefreshToken.issue(loginId, memberId, expiresAt,
			tokenPair.refreshToken(), tokenEncoder);
	}

	@Override
	public void logout(String accessToken, String refreshToken) {
		TokenClaims refreshClaims = tokenFinder.verifyRefreshToken(refreshToken);
		TokenClaims accessClaims = validAccessClaims(accessToken);
		if (accessClaims != null) {
			validateSameLogin(accessClaims, refreshClaims);
			blacklistUntil(accessClaims.tokenId(), accessClaims.expiresAt());
		}

		blacklistUntil(refreshClaims.tokenId(), refreshClaims.expiresAt());
		refreshTokenRepository.deleteByLoginId(refreshClaims.loginId());
	}
	private TokenClaims validAccessClaims(String accessToken) {
		if (accessToken == null) {
			return null;
		}
		try {
			return tokenFinder.verifyAccessToken(accessToken);
		} catch (BusinessException exception) {
			// Access Token이 만료됐어도 Refresh Token으로 로그아웃한다.
			return null;
		}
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
