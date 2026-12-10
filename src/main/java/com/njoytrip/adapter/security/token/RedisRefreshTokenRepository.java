package com.njoytrip.adapter.security.token;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Repository;

import com.njoytrip.application.auth.RefreshToken;
import com.njoytrip.application.auth.required.RefreshTokenRepository;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.json.JsonMapper;

@Repository
@RequiredArgsConstructor
public class RedisRefreshTokenRepository implements RefreshTokenRepository {

	private static final String KEY_PREFIX = "auth:refresh:";
	/**
	 * 일반적인 조회 → 비교 → 저장은 두 요청이 동시에 조회하면 둘 다 기존 토큰을 확인하고 새 토큰을 저장할 수 있다.
	 * Lua 스크립트를 통해 이 과정을 하나의 원자적 작업으로 실행하여 중복 재발급을 막는다.
	 **/
	private static final DefaultRedisScript<Long> REPLACE_IF_MATCHES = new DefaultRedisScript<>("""
		local current = redis.call('GET', KEYS[1])
		if not current or cjson.decode(current).tokenHash ~= ARGV[1] then
		    return 0
		end
		redis.call('PSETEX', KEYS[1], ARGV[3], ARGV[2])
		return 1
		""", Long.class);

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
	public boolean replaceIfMatches(UUID loginId, String expectedHash, RefreshToken replacement) {
		Duration ttl = Duration.between(Instant.now(), replacement.expiresAt());
		if (!ttl.isPositive()) {
			throw new IllegalArgumentException("Refresh token TTL은 0보다 커야합니다.");
		}
		Long result = redis.execute(REPLACE_IF_MATCHES, List.of(key(loginId)), expectedHash,
			jsonMapper.writeValueAsString(replacement), Long.toString(ttl.toMillis()));
		return Long.valueOf(1).equals(result);
	}

	@Override
	public void deleteByLoginId(UUID loginId) {
		redis.delete(key(loginId));
	}

	private String key(UUID loginId) {
		return KEY_PREFIX + loginId;
	}
}
