package com.njoytrip.adapter.security.token;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import com.njoytrip.application.auth.RefreshToken;
import com.njoytrip.application.auth.required.RefreshTokenRepository;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.json.JsonMapper;

@Repository
@RequiredArgsConstructor
public class RedisRefreshTokenRepository implements RefreshTokenRepository {

	private static final String KEY_PREFIX = "auth:refresh:";

	private final StringRedisTemplate redis;
	private final JsonMapper jsonMapper;

	@Override
	public void save(RefreshToken refreshToken) {
		Duration ttl = Duration.between(Instant.now(), refreshToken.expiresAt());
		if (!ttl.isPositive()) {
			throw new IllegalArgumentException("Refresh token TTL은 0보다 커야합니다.");
		}

		redis.opsForValue().set(
			key(refreshToken.loginId()),
			jsonMapper.writeValueAsString(refreshToken),
			ttl
		);
	}

	@Override
	public Optional<RefreshToken> findByLoginId(UUID loginId) {
		return Optional.ofNullable(redis.opsForValue().get(key(loginId)))
			.map(value -> jsonMapper.readValue(value, RefreshToken.class));
	}

	@Override
	public void deleteByLoginId(UUID loginId) {
		redis.delete(key(loginId));
	}

	private String key(UUID loginId) {
		return KEY_PREFIX + loginId;
	}
}
