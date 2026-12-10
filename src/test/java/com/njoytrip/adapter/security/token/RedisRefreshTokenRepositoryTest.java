package com.njoytrip.adapter.security.token;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.BDDMockito.*;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.script.RedisScript;

import com.njoytrip.application.auth.RefreshToken;

import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class RedisRefreshTokenRepositoryTest {

	@Mock
	private StringRedisTemplate redis;

	@Mock
	private ValueOperations<String, String> values;

	@Test
	void save() {
		given(redis.opsForValue()).willReturn(values);
		RedisRefreshTokenRepository repository =
			new RedisRefreshTokenRepository(redis, JsonMapper.builder().build());
		RefreshToken token = new RefreshToken(
			UUID.randomUUID(), 1L, Instant.now().plusSeconds(60), "token-hash"
		);
		String key = "auth:refresh:" + token.loginId();

		repository.save(token);

		ArgumentCaptor<String> value = ArgumentCaptor.forClass(String.class);
		ArgumentCaptor<Duration> ttl = ArgumentCaptor.forClass(Duration.class);
		then(values).should().set(eq(key), value.capture(), ttl.capture());
		assertThat(value.getValue()).contains("token-hash");
		assertThat(ttl.getValue()).isPositive();
	}

	@Test
	void read() {
		RedisRefreshTokenRepository repository =
			new RedisRefreshTokenRepository(redis, JsonMapper.builder().build());
		RefreshToken token = new RefreshToken(
			UUID.randomUUID(), 1L, Instant.now().plusSeconds(60), "token-hash"
		);
		given(redis.opsForValue()).willReturn(values);
		given(values.get("auth:refresh:" + token.loginId()))
			.willReturn(JsonMapper.builder().build().writeValueAsString(token));

		assertThat(repository.findByLoginId(token.loginId())).contains(token);
	}

	@Test
	void replaceIfMatches() {
		RedisRefreshTokenRepository repository =
			new RedisRefreshTokenRepository(redis, JsonMapper.builder().build());
		RefreshToken replacement = new RefreshToken(
			UUID.randomUUID(), 1L, Instant.now().plusSeconds(60), "new-hash"
		);
		given(redis.execute(org.mockito.ArgumentMatchers.<RedisScript<Long>>any(),
			anyList(), any(), any(), any()))
			.willReturn(1L);

		assertThat(repository.replaceIfMatches(
			replacement.loginId(), "old-hash", replacement)).isTrue();
	}

	@Test
	void replaceIfMatchesRejectsChangedToken() {
		RedisRefreshTokenRepository repository =
			new RedisRefreshTokenRepository(redis, JsonMapper.builder().build());
		RefreshToken replacement = new RefreshToken(
			UUID.randomUUID(), 1L, Instant.now().plusSeconds(60), "new-hash"
		);
		given(redis.execute(org.mockito.ArgumentMatchers.<RedisScript<Long>>any(),
			anyList(), any(), any(), any()))
			.willReturn(0L);

		assertThat(repository.replaceIfMatches(
			replacement.loginId(), "old-hash", replacement)).isFalse();
	}

	@Test
	void replaceIfMatchesRejectsExpiredReplacement() {
		RedisRefreshTokenRepository repository =
			new RedisRefreshTokenRepository(redis, JsonMapper.builder().build());
		RefreshToken replacement = new RefreshToken(
			UUID.randomUUID(), 1L, Instant.now().minusSeconds(1), "new-hash"
		);

		assertThatThrownBy(() -> repository.replaceIfMatches(
			replacement.loginId(), "old-hash", replacement))
			.isInstanceOf(IllegalArgumentException.class);
		then(redis).shouldHaveNoInteractions();
	}

	@Test
	void rejectExpired() {
		RedisRefreshTokenRepository repository =
			new RedisRefreshTokenRepository(redis, JsonMapper.builder().build());
		RefreshToken token = new RefreshToken(
			UUID.randomUUID(), 1L, Instant.now().minusSeconds(1), "token-hash"
		);

		assertThatThrownBy(() -> repository.save(token))
			.isInstanceOf(IllegalArgumentException.class);
		then(redis).shouldHaveNoInteractions();
	}

	@Test
	void delete() {
		RedisRefreshTokenRepository repository =
			new RedisRefreshTokenRepository(redis, JsonMapper.builder().build());
		UUID loginId = UUID.randomUUID();

		repository.deleteByLoginId(loginId);

		then(redis).should().delete("auth:refresh:" + loginId);
	}
}
