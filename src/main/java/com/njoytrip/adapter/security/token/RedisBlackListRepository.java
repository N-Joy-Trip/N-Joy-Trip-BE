package com.njoytrip.adapter.security.token;

import java.time.Duration;
import java.util.UUID;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import com.njoytrip.application.auth.required.BlackListRepository;

import lombok.RequiredArgsConstructor;

@Repository
@RequiredArgsConstructor
public class RedisBlackListRepository implements BlackListRepository {

	private static final String KEY_PREFIX = "auth:blacklist:";

	private final StringRedisTemplate redis;

	@Override
	public void save(UUID jti, Duration ttl) {
		if (ttl.isZero() || ttl.isNegative()) {
			throw new IllegalArgumentException("Blacklist TTL은 0보다 커야합니다.");
		}
		redis.opsForValue().set(key(jti), "1", ttl);
	}

	@Override
	public boolean existsByJti(UUID jti) {
		return Boolean.TRUE.equals(redis.hasKey(key(jti)));
	}

	private String key(UUID jti) {
		return KEY_PREFIX + jti;
	}
}
