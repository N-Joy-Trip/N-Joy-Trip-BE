package com.njoytrip.adapter.integration.upload;

import java.time.Duration;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Repository;

import com.njoytrip.application.fileupload.required.PresignedKeyRepository;
import com.njoytrip.application.fileupload.PresignedKey;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.json.JsonMapper;

@Repository
@RequiredArgsConstructor
public class RedisPresignedKeyRepository implements PresignedKeyRepository {

	private static final Duration TTL = Duration.ofMinutes(7);
	private static final String KEY_PREFIX = "presigned-upload:";

	private final StringRedisTemplate redis;
	private final JsonMapper jsonMapper;

	@Override
	public PresignedKey save(PresignedKey presignedKey) {
		redis.opsForValue().set(key(presignedKey.objectKey()),
			jsonMapper.writeValueAsString(presignedKey), TTL);
		return presignedKey;
	}

	@Override
	public Optional<PresignedKey> findByObjectKey(UUID objectKey) {
		String value = redis.opsForValue().get(key(objectKey));
		if (value == null) {
			return Optional.empty();
		}
		return Optional.of(jsonMapper.readValue(value, PresignedKey.class));
	}

	@Override
	public void deleteByObjectKey(UUID objectKey) {
		redis.delete(key(objectKey));
	}

	private String key(UUID objectKey) {
		return KEY_PREFIX + objectKey;
	}
}
