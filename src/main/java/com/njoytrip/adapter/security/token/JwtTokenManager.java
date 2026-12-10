package com.njoytrip.adapter.security.token;

import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import javax.crypto.SecretKey;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.njoytrip.application.auth.TokenClaims;
import com.njoytrip.application.auth.required.TokenManager;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;

@Component
public class JwtTokenManager implements TokenManager {

	private static final String CLAIM_LOGIN_ID = "loginId";
	private static final String CLAIM_TYPE = "type";
	private static final String ACCESS = "ACCESS";
	private static final String REFRESH = "REFRESH";

	@Value("${auth.token.jwt-secret-key}")
	private String secretKey;

	private SecretKey signingKey;

	@PostConstruct
	void initializeKey() {
		signingKey = Keys.hmacShaKeyFor(Decoders.BASE64.decode(secretKey));
	}

	@Override
	public String issueAccessToken(UUID loginId, Long memberId, Instant expiresAt) {
		return issue(loginId, memberId, expiresAt, ACCESS);
	}

	@Override
	public String issueRefreshToken(UUID loginId, Long memberId, Instant expiresAt) {
		return issue(loginId, memberId, expiresAt, REFRESH);
	}

	@Override
	public TokenClaims verifyAccessToken(String token) {
		return verify(token, ACCESS);
	}

	@Override
	public TokenClaims verifyRefreshToken(String token) {
		return verify(token, REFRESH);
	}

	private TokenClaims verify(String token, String expectedType) {
		Claims claims = Jwts.parser()
			.verifyWith(signingKey)
			.require(CLAIM_TYPE, expectedType)
			.build()
			.parseSignedClaims(token)
			.getPayload();

		return new TokenClaims(
			UUID.fromString(claims.get(CLAIM_LOGIN_ID, String.class)),
			Long.valueOf(claims.getSubject()),
			UUID.fromString(claims.getId()),
			claims.getExpiration().toInstant()
		);
	}

	private String issue(UUID loginId, Long memberId, Instant expiresAt, String type) {
		return Jwts.builder()
			.subject(memberId.toString())
			.id(UUID.randomUUID().toString())
			.claim(CLAIM_LOGIN_ID, loginId.toString())
			.claim(CLAIM_TYPE, type)
			.issuedAt(Date.from(Instant.now()))
			.expiration(Date.from(expiresAt))
			.signWith(signingKey, Jwts.SIG.HS256)
			.compact();
	}
}
