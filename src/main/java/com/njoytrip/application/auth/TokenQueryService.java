package com.njoytrip.application.auth;

import java.util.UUID;

import org.springframework.stereotype.Service;

import com.njoytrip.application.auth.provider.TokenFinder;
import com.njoytrip.application.auth.required.BlackListRepository;
import com.njoytrip.application.auth.required.RefreshTokenRepository;
import com.njoytrip.application.auth.required.TokenEncoder;
import com.njoytrip.application.auth.required.TokenManager;
import com.njoytrip.application.common.BusinessException;

import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class TokenQueryService implements TokenFinder {
	private final RefreshTokenRepository refreshTokenRepository;
	private final TokenManager tokenManager;
	private final BlackListRepository blackListRepository;
	private final TokenEncoder tokenEncoder;

	@Override
	public RefreshToken findByLoginId(UUID loginId) {
		return refreshTokenRepository.findByLoginId(loginId).orElseThrow(() ->
			new BusinessException(TokenErrorCode.TOKEN_UNAUTHORIZED)
		);
	}

	@Override
	public TokenClaims verifyAccessToken(String token) {
		TokenClaims claims;
		try {
			claims = tokenManager.verifyAccessToken(token);
		} catch (JwtException | IllegalArgumentException | NullPointerException exception) {
			throw new BusinessException(TokenErrorCode.TOKEN_UNAUTHORIZED);
		}
		rejectBlacklisted(claims);
		return claims;
	}

	@Override
	public TokenClaims verifyRefreshToken(String token) {
		TokenClaims claims;
		try {
			claims = tokenManager.verifyRefreshToken(token);
		} catch (JwtException | IllegalArgumentException | NullPointerException exception) {
			throw new BusinessException(TokenErrorCode.TOKEN_UNAUTHORIZED);
		}
		rejectBlacklisted(claims);
		RefreshToken stored = findByLoginId(claims.loginId());
		if (!stored.memberId().equals(claims.memberId())
			|| !stored.matchesToken(token, tokenEncoder)) {
			throw new BusinessException(TokenErrorCode.TOKEN_UNAUTHORIZED);
		}
		return claims;
	}

	private void rejectBlacklisted(TokenClaims claims) {
		if (blackListRepository.existsByJti(claims.tokenId())) {
			throw new BusinessException(TokenErrorCode.TOKEN_UNAUTHORIZED);
		}
	}
}
