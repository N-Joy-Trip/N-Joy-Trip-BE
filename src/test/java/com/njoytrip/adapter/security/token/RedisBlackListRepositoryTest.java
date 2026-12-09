package com.njoytrip.adapter.security.token;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.BDDMockito.*;

import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

@ExtendWith(MockitoExtension.class)
class RedisBlackListRepositoryTest {

	@Mock
	private StringRedisTemplate redis;

	@Mock
	private ValueOperations<String, String> values;

	@Test
	void save() {
		UUID jti = UUID.randomUUID();
		Duration ttl = Duration.ofMinutes(30);
		String key = "auth:blacklist:" + jti;
		given(redis.opsForValue()).willReturn(values);
		RedisBlackListRepository repository = new RedisBlackListRepository(redis);

		repository.save(jti, ttl);

		then(values).should().set(key, "1", ttl);
	}

	@Test
	void find() {
		UUID jti = UUID.randomUUID();
		String key = "auth:blacklist:" + jti;
		given(redis.hasKey(key)).willReturn(true, false);
		RedisBlackListRepository repository = new RedisBlackListRepository(redis);

		assertThat(repository.existsByJti(jti)).isTrue();
		assertThat(repository.existsByJti(jti)).isFalse();
	}

	@Test
	void rejectsNonPositiveTtl() {
		UUID jti = UUID.randomUUID();
		RedisBlackListRepository repository = new RedisBlackListRepository(redis);

		assertThatThrownBy(() -> repository.save(jti, Duration.ZERO))
			.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> repository.save(jti, Duration.ofSeconds(-1)))
			.isInstanceOf(IllegalArgumentException.class);
		then(redis).shouldHaveNoInteractions();
	}
}
