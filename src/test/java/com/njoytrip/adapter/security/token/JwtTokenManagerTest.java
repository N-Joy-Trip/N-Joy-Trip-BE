package com.njoytrip.adapter.security.token;

import static org.assertj.core.api.Assertions.*;

import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.njoytrip.application.auth.TokenClaims;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;

class JwtTokenManagerTest {

	private static final String SECRET_KEY = "MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=";

	private JwtTokenManager manager;

	@BeforeEach
	void setUp() {
		manager = new JwtTokenManager();
		ReflectionTestUtils.setField(manager, "secretKey", SECRET_KEY);
		manager.initializeKey();
	}

	@Test
	void issuesAccessToken() {
		UUID loginId = UUID.randomUUID();
		Instant expiresAt = Instant.now().plusSeconds(1800);

		Claims claims = claims(manager.issueAccessToken(loginId, 1L, expiresAt));

		assertThat(claims.getSubject()).isEqualTo("1");
		assertThat(claims.getId()).isNotBlank();
		assertThat(claims.get("loginId", String.class)).isEqualTo(loginId.toString());
		assertThat(claims.get("type", String.class)).isEqualTo("ACCESS");
		assertThat(claims.getExpiration().toInstant().getEpochSecond())
			.isEqualTo(expiresAt.getEpochSecond());
	}

	@Test
	void issuesRefreshToken() {
		UUID loginId = UUID.randomUUID();
		Instant expiresAt = Instant.now().plusSeconds(3600);

		Claims claims = claims(manager.issueRefreshToken(loginId, 2L, expiresAt));

		assertThat(claims.getSubject()).isEqualTo("2");
		assertThat(claims.getId()).isNotBlank();
		assertThat(claims.get("loginId", String.class)).isEqualTo(loginId.toString());
		assertThat(claims.get("type", String.class)).isEqualTo("REFRESH");
		assertThat(claims.getExpiration().toInstant().getEpochSecond())
			.isEqualTo(expiresAt.getEpochSecond());
	}

	@Test
	void verifiesAccessToken() {
		UUID loginId = UUID.randomUUID();
		String token = manager.issueAccessToken(loginId, 1L, Instant.now().plusSeconds(60));

		TokenClaims claims = manager.verifyAccessToken(token);

		assertThat(claims.loginId()).isEqualTo(loginId);
		assertThat(claims.memberId()).isEqualTo(1L);
		assertThat(claims.tokenId()).isNotNull();
		assertThat(claims.expiresAt()).isAfter(Instant.now());
	}

	@Test
	void verifiesRefreshToken() {
		UUID loginId = UUID.randomUUID();
		String token = manager.issueRefreshToken(loginId, 2L, Instant.now().plusSeconds(60));

		TokenClaims claims = manager.verifyRefreshToken(token);

		assertThat(claims.loginId()).isEqualTo(loginId);
		assertThat(claims.memberId()).isEqualTo(2L);
		assertThat(claims.tokenId()).isNotNull();
	}

	@Test
	void rejectsWrongTokenType() {
		String refreshToken = manager.issueRefreshToken(
			UUID.randomUUID(), 1L, Instant.now().plusSeconds(60));

		assertThatExceptionOfType(JwtException.class)
			.isThrownBy(() -> manager.verifyAccessToken(refreshToken));
	}

	@Test
	void rejectsInvalidSignature() {
		String token = manager.issueRefreshToken(
			UUID.randomUUID(), 1L, Instant.now().plusSeconds(60));
		String tampered = token.substring(0, token.lastIndexOf('.') + 1) + "invalid-signature";

		assertThatExceptionOfType(JwtException.class)
			.isThrownBy(() -> manager.verifyRefreshToken(tampered));
	}

	@Test
	void rejectsExpiredToken() {
		String token = manager.issueAccessToken(
			UUID.randomUUID(), 1L, Instant.now().minusSeconds(1));

		assertThatExceptionOfType(JwtException.class)
			.isThrownBy(() -> manager.verifyAccessToken(token));
	}

	@Test
	void rejectsMissingClaims() {
		String token = Jwts.builder()
			.subject("1")
			.claim("type", "ACCESS")
			.expiration(Date.from(Instant.now().plusSeconds(60)))
			.signWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(SECRET_KEY)), Jwts.SIG.HS256)
			.compact();

		assertThatExceptionOfType(NullPointerException.class)
			.isThrownBy(() -> manager.verifyAccessToken(token));
	}

	private Claims claims(String token) {
		return Jwts.parser()
			.verifyWith(Keys.hmacShaKeyFor(Decoders.BASE64.decode(SECRET_KEY)))
			.build()
			.parseSignedClaims(token)
			.getPayload();
	}
}
