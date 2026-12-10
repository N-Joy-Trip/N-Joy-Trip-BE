package com.njoytrip.adapter.integration.upload;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.BDDMockito.*;

import java.time.Duration;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import com.njoytrip.application.fileupload.PresignedKey;
import com.njoytrip.application.fileupload.Purpose;

import tools.jackson.databind.json.JsonMapper;

@ExtendWith(MockitoExtension.class)
class RedisPresignedKeyRepositoryTest {

	@Mock
	private StringRedisTemplate redis;

	@Mock
	private ValueOperations<String, String> values;

	@Test
	void savePresignedKey() {
		PresignedKey presignedKey = PresignedKey.issue(1L, Purpose.MEMBER_PROFILE_IMAGE,
			"image/webp", 1024L);
		String key = "presigned-upload:" + presignedKey.objectKey();
		JsonMapper jsonMapper = JsonMapper.builder().build();
		RedisPresignedKeyRepository repository = new RedisPresignedKeyRepository(redis, jsonMapper);
		given(redis.opsForValue()).willReturn(values);

		PresignedKey saved = repository.save(presignedKey);

		ArgumentCaptor<String> json = ArgumentCaptor.forClass(String.class);
		then(values).should().set(eq(key), json.capture(), eq(Duration.ofMinutes(7)));
		assertThat(saved).isEqualTo(presignedKey);
		assertThat(jsonMapper.readValue(json.getValue(), PresignedKey.class)).isEqualTo(presignedKey);
	}

	@Test
	void findPresignedKey() {
		PresignedKey presignedKey = PresignedKey.issue(1L, Purpose.MEMBER_PROFILE_IMAGE,
			"image/webp", 1024L);
		String key = "presigned-upload:" + presignedKey.objectKey();
		JsonMapper jsonMapper = JsonMapper.builder().build();
		given(redis.opsForValue()).willReturn(values);
		given(values.get(key)).willReturn(jsonMapper.writeValueAsString(presignedKey));
		RedisPresignedKeyRepository repository = new RedisPresignedKeyRepository(redis, jsonMapper);

		var result = repository.findByObjectKey(presignedKey.objectKey());

		assertThat(result).contains(presignedKey);
	}

	@Test
	void findMissingPresignedKey() {
		UUID objectKey = UUID.randomUUID();
		given(redis.opsForValue()).willReturn(values);
		RedisPresignedKeyRepository repository = new RedisPresignedKeyRepository(redis, JsonMapper.builder().build());

		var result = repository.findByObjectKey(objectKey);

		assertThat(result).isEmpty();
		then(values).should().get("presigned-upload:" + objectKey);
	}

	@Test
	void deletePresignedKey() {
		UUID objectKey = UUID.randomUUID();
		RedisPresignedKeyRepository repository = new RedisPresignedKeyRepository(redis, JsonMapper.builder().build());

		repository.deleteByObjectKey(objectKey);

		then(redis).should().delete("presigned-upload:" + objectKey);
	}
}
