package com.njoytrip.application.auth.provider;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.BDDMockito.*;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.njoytrip.application.auth.RefreshToken;
import com.njoytrip.application.auth.TokenClaims;
import com.njoytrip.application.auth.TokenErrorCode;
import com.njoytrip.application.auth.TokenQueryService;
import com.njoytrip.application.auth.required.BlackListRepository;
import com.njoytrip.application.auth.required.RefreshTokenRepository;
import com.njoytrip.application.auth.required.TokenEncoder;
import com.njoytrip.application.auth.required.TokenManager;
import com.njoytrip.application.common.BusinessException;

import io.jsonwebtoken.MalformedJwtException;

@ExtendWith(MockitoExtension.class)
class TokenFinderTest {

	@Mock
	private RefreshTokenRepository repository;

	@Mock
	private TokenManager tokenManager;

	@Mock
	private BlackListRepository blackListRepository;

	@Mock
	private TokenEncoder tokenEncoder;

	@InjectMocks
	private TokenQueryService service;

	@Test
	void findByLoginId() {
		UUID loginId = UUID.randomUUID();
		RefreshToken token = new RefreshToken(
			loginId, 1L, Instant.now().plusSeconds(60), "hash"
		);

		given(repository.findByLoginId(loginId)).willReturn(Optional.of(token));

		RefreshToken result = service.findByLoginId(loginId);

		assertThat(result).isSameAs(token);
	}

	@Test
	void findByLoginIdFail() {
		UUID loginId = UUID.randomUUID();
		given(repository.findByLoginId(loginId)).willReturn(Optional.empty());

		assertThatThrownBy(() ->
			service.findByLoginId(loginId)
		).isInstanceOf(BusinessException.class);
	}

	@Test
	void verifyAccessToken() {
		TokenClaims claims = new TokenClaims(UUID.randomUUID(), 1L, UUID.randomUUID(),
			Instant.now().plusSeconds(60));
		given(tokenManager.verifyAccessToken("access")).willReturn(claims);

		assertThat(service.verifyAccessToken("access"))
			.isSameAs(claims);
	}

	@Test
	void verifyRefreshToken() {
		TokenClaims claims = new TokenClaims(UUID.randomUUID(), 1L, UUID.randomUUID(),
			Instant.now().plusSeconds(60));
		RefreshToken stored = new RefreshToken(claims.loginId(), 1L,
			claims.expiresAt(), "hash");
		given(tokenManager.verifyRefreshToken("refresh")).willReturn(claims);
		given(repository.findByLoginId(claims.loginId())).willReturn(Optional.of(stored));
		given(tokenEncoder.matches("refresh", "hash")).willReturn(true);

		assertThat(service.verifyRefreshToken("refresh"))
			.isSameAs(claims);
	}

	@Test
	void rejectBlacklistedAccessToken() {
		TokenClaims claims = new TokenClaims(UUID.randomUUID(), 1L, UUID.randomUUID(),
			Instant.now().plusSeconds(60));
		given(tokenManager.verifyAccessToken("access")).willReturn(claims);
		given(blackListRepository.existsByJti(claims.tokenId())).willReturn(true);

		assertThatThrownBy(() -> service.verifyAccessToken("access"))
			.isInstanceOf(BusinessException.class);
	}

	@Test
	void rejectBlacklistedRefreshToken() {
		TokenClaims claims = new TokenClaims(UUID.randomUUID(), 1L, UUID.randomUUID(),
			Instant.now().plusSeconds(60));
		given(tokenManager.verifyRefreshToken("refresh")).willReturn(claims);
		given(blackListRepository.existsByJti(claims.tokenId())).willReturn(true);

		assertThatThrownBy(() -> service.verifyRefreshToken("refresh"))
			.isInstanceOf(BusinessException.class);
	}

	@Test
	void rejectRefreshTokenWithDifferentHash() {
		TokenClaims claims = new TokenClaims(UUID.randomUUID(), 1L, UUID.randomUUID(),
			Instant.now().plusSeconds(60));
		RefreshToken stored = new RefreshToken(claims.loginId(), 1L,
			claims.expiresAt(), "hash");
		given(tokenManager.verifyRefreshToken("refresh")).willReturn(claims);
		given(repository.findByLoginId(claims.loginId())).willReturn(Optional.of(stored));

		assertThatThrownBy(() -> service.verifyRefreshToken("refresh"))
			.isInstanceOf(BusinessException.class);
	}

	@Test
	void rejectRefreshTokenWithDifferentMember() {
		TokenClaims claims = new TokenClaims(UUID.randomUUID(), 1L, UUID.randomUUID(),
			Instant.now().plusSeconds(60));
		RefreshToken stored = new RefreshToken(claims.loginId(), 2L,
			claims.expiresAt(), "hash");
		given(tokenManager.verifyRefreshToken("refresh")).willReturn(claims);
		given(repository.findByLoginId(claims.loginId())).willReturn(Optional.of(stored));

		assertThatThrownBy(() -> service.verifyRefreshToken("refresh"))
			.isInstanceOf(BusinessException.class);
		then(tokenEncoder).shouldHaveNoInteractions();
	}

	@Test
	void rejectInvalidAccessToken() {
		given(tokenManager.verifyAccessToken("invalid"))
			.willThrow(new MalformedJwtException("Invalid token"));

		assertThatThrownBy(() -> service.verifyAccessToken("invalid"))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getErrorCode())
					.isEqualTo(TokenErrorCode.TOKEN_UNAUTHORIZED));
	}

	@Test
	void rejectInvalidRefreshToken() {
		given(tokenManager.verifyRefreshToken("invalid"))
			.willThrow(new MalformedJwtException("Invalid token"));

		assertThatThrownBy(() -> service.verifyRefreshToken("invalid"))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getErrorCode())
					.isEqualTo(TokenErrorCode.TOKEN_UNAUTHORIZED));
	}

	@Test
	void rejectMissingClaims() {
		given(tokenManager.verifyAccessToken("missing"))
			.willThrow(new NullPointerException());

		assertThatThrownBy(() -> service.verifyAccessToken("missing"))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getErrorCode())
					.isEqualTo(TokenErrorCode.TOKEN_UNAUTHORIZED));
	}

	@Test
	void rejectInvalidClaimFormat() {
		given(tokenManager.verifyRefreshToken("invalid-id"))
			.willThrow(new IllegalArgumentException());

		assertThatThrownBy(() -> service.verifyRefreshToken("invalid-id"))
			.isInstanceOfSatisfying(BusinessException.class,
				error -> assertThat(error.getErrorCode())
					.isEqualTo(TokenErrorCode.TOKEN_UNAUTHORIZED));
	}
}
