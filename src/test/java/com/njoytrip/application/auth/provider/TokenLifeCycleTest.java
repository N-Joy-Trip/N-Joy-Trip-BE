package com.njoytrip.application.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import com.njoytrip.application.auth.required.BlackListRepository;
import com.njoytrip.application.auth.required.RefreshTokenRepository;
import com.njoytrip.application.auth.required.TokenEncoder;
import com.njoytrip.application.auth.required.TokenManager;
import com.njoytrip.application.auth.provider.TokenFinder;
import com.njoytrip.application.common.BusinessException;

@ExtendWith(MockitoExtension.class)
class TokenLifeCycleTest {

	@Mock
	private RefreshTokenRepository refreshTokenRepository;

	@Mock
	private BlackListRepository blackListRepository;

	@Mock
	private TokenEncoder tokenEncoder;

	@Mock
	private TokenManager tokenManager;

	@Mock
	private TokenFinder tokenFinder;

	@InjectMocks
	private TokenModifyService service;

	@BeforeEach
	void setUp() {
		ReflectionTestUtils.setField(service, "accessTtl", Duration.ofMinutes(30));
		ReflectionTestUtils.setField(service, "refreshTtl", Duration.ofDays(14));
	}

	@Test
	void issue() {
		Long memberId = 1L;
		given(tokenManager.issueAccessToken(any(), eq(memberId), any()))
			.willReturn("access");
		given(tokenManager.issueRefreshToken(any(), eq(memberId), any()))
			.willReturn("refresh");
		given(tokenEncoder.encode("refresh")).willReturn("hash");

		TokenPair result = service.issue(memberId);

		assertThat(result).isEqualTo(new TokenPair("access", "refresh"));

		ArgumentCaptor<RefreshToken> captor =
			ArgumentCaptor.forClass(RefreshToken.class);
		then(refreshTokenRepository).should().save(captor.capture());

		RefreshToken stored = captor.getValue();
		assertThat(stored.memberId()).isEqualTo(memberId);
		assertThat(stored.tokenHash()).isEqualTo("hash");
		assertThat(stored.expiresAt()).isAfter(Instant.now());

		then(tokenManager).should().issueAccessToken(
			eq(stored.loginId()), eq(memberId), any()
		);
		then(tokenManager).should().issueRefreshToken(
			stored.loginId(), memberId, stored.expiresAt()
		);
	}

	@Test
	void reissue() {
		UUID loginId = UUID.randomUUID();
		TokenClaims claims = new TokenClaims(loginId, 1L, UUID.randomUUID(),
			Instant.now().plusSeconds(60));
		given(tokenFinder.verifyRefreshToken("old-refresh")).willReturn(claims);
		given(tokenManager.issueAccessToken(eq(loginId), eq(1L), any()))
			.willReturn("new-access");
		given(tokenManager.issueRefreshToken(eq(loginId), eq(1L), any()))
			.willReturn("new-refresh");
		given(tokenEncoder.encode("old-refresh")).willReturn("old-hash");
		given(tokenEncoder.encode("new-refresh")).willReturn("new-hash");
		given(refreshTokenRepository.replaceIfMatches(eq(loginId), eq("old-hash"), any()))
			.willReturn(true);

		TokenPair result = service.reissue("old-refresh");

		assertThat(result).isEqualTo(new TokenPair("new-access", "new-refresh"));
		ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
		then(refreshTokenRepository).should()
			.replaceIfMatches(eq(loginId), eq("old-hash"), captor.capture());
		assertThat(captor.getValue().tokenHash()).isEqualTo("new-hash");
		assertThat(captor.getValue().expiresAt()).isAfter(Instant.now());
	}

	@Test
	void reissueRejectsAlreadyUsedToken() {
		UUID loginId = UUID.randomUUID();
		TokenClaims claims = new TokenClaims(loginId, 1L, UUID.randomUUID(),
			Instant.now().plusSeconds(60));
		given(tokenFinder.verifyRefreshToken("old-refresh")).willReturn(claims);
		given(tokenManager.issueAccessToken(eq(loginId), eq(1L), any()))
			.willReturn("new-access");
		given(tokenManager.issueRefreshToken(eq(loginId), eq(1L), any()))
			.willReturn("new-refresh");
		given(tokenEncoder.encode("old-refresh")).willReturn("old-hash");
		given(tokenEncoder.encode("new-refresh")).willReturn("new-hash");

		assertThatThrownBy(() -> service.reissue("old-refresh"))
			.isInstanceOf(BusinessException.class);
	}

	@Test
	void logout() {
		UUID loginId = UUID.randomUUID();
		TokenClaims access = new TokenClaims(loginId, 1L, UUID.randomUUID(),
			Instant.now().plusSeconds(30));
		TokenClaims refresh = new TokenClaims(loginId, 1L, UUID.randomUUID(),
			Instant.now().plusSeconds(60));
		given(tokenFinder.verifyAccessToken("access")).willReturn(access);
		given(tokenFinder.verifyRefreshToken("refresh")).willReturn(refresh);

		service.logout("access", "refresh");

		ArgumentCaptor<Duration> accessTtl = ArgumentCaptor.forClass(Duration.class);
		ArgumentCaptor<Duration> refreshTtl = ArgumentCaptor.forClass(Duration.class);
		then(blackListRepository).should().save(eq(access.tokenId()), accessTtl.capture());
		then(blackListRepository).should().save(eq(refresh.tokenId()), refreshTtl.capture());
		assertThat(accessTtl.getValue())
			.isPositive()
			.isLessThanOrEqualTo(Duration.ofSeconds(30));
		assertThat(refreshTtl.getValue())
			.isPositive()
			.isLessThanOrEqualTo(Duration.ofSeconds(60));
		then(refreshTokenRepository).should().deleteByLoginId(loginId);
	}

	@Test
	void logoutInvalidRefreshToken() {
		given(tokenFinder.verifyRefreshToken("refresh"))
			.willThrow(new BusinessException(TokenErrorCode.TOKEN_UNAUTHORIZED));

		assertThatThrownBy(() -> service.logout("access", "refresh"))
			.isInstanceOf(BusinessException.class);

		then(blackListRepository).shouldHaveNoInteractions();
		then(refreshTokenRepository).shouldHaveNoInteractions();
	}

	@Test
	void logoutDifferentLoginFails() {
		TokenClaims access = new TokenClaims(UUID.randomUUID(), 1L, UUID.randomUUID(),
			Instant.now().plusSeconds(30));
		TokenClaims refresh = new TokenClaims(UUID.randomUUID(), 1L, UUID.randomUUID(),
			Instant.now().plusSeconds(60));
		given(tokenFinder.verifyAccessToken("access")).willReturn(access);
		given(tokenFinder.verifyRefreshToken("refresh")).willReturn(refresh);

		assertThatThrownBy(() -> service.logout("access", "refresh"))
			.isInstanceOf(BusinessException.class);
		then(blackListRepository).shouldHaveNoInteractions();
		then(refreshTokenRepository).shouldHaveNoInteractions();
	}

	@Test
	void logoutDifferentMemberFails() {
		UUID loginId = UUID.randomUUID();
		TokenClaims access = new TokenClaims(loginId, 1L, UUID.randomUUID(),
			Instant.now().plusSeconds(30));
		TokenClaims refresh = new TokenClaims(loginId, 2L, UUID.randomUUID(),
			Instant.now().plusSeconds(60));
		given(tokenFinder.verifyAccessToken("access")).willReturn(access);
		given(tokenFinder.verifyRefreshToken("refresh")).willReturn(refresh);

		assertThatThrownBy(() -> service.logout("access", "refresh"))
			.isInstanceOf(BusinessException.class);
		then(blackListRepository).shouldHaveNoInteractions();
		then(refreshTokenRepository).shouldHaveNoInteractions();
	}

	@Test
	void logoutSkipsExpiredAccessTokenBlacklist() {
		UUID loginId = UUID.randomUUID();
		TokenClaims access = new TokenClaims(loginId, 1L, UUID.randomUUID(),
			Instant.now().minusSeconds(1));
		TokenClaims refresh = new TokenClaims(loginId, 1L, UUID.randomUUID(),
			Instant.now().plusSeconds(60));
		given(tokenFinder.verifyAccessToken("access")).willReturn(access);
		given(tokenFinder.verifyRefreshToken("refresh")).willReturn(refresh);

		service.logout("access", "refresh");

		then(blackListRepository).should().save(eq(refresh.tokenId()), any());
		then(blackListRepository).shouldHaveNoMoreInteractions();
		then(refreshTokenRepository).should().deleteByLoginId(loginId);
	}

	@Test
	void logoutWithExpiredAccessToken() {
		UUID loginId = UUID.randomUUID();
		TokenClaims refresh = new TokenClaims(loginId, 1L, UUID.randomUUID(),
			Instant.now().plusSeconds(60));
		given(tokenFinder.verifyRefreshToken("refresh")).willReturn(refresh);
		given(tokenFinder.verifyAccessToken("expired"))
			.willThrow(new BusinessException(TokenErrorCode.TOKEN_UNAUTHORIZED));

		service.logout("expired", "refresh");

		then(blackListRepository).should().save(eq(refresh.tokenId()), any());
		then(blackListRepository).shouldHaveNoMoreInteractions();
		then(refreshTokenRepository).should().deleteByLoginId(loginId);
	}
}
