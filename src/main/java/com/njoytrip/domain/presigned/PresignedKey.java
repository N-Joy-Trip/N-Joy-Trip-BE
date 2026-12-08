package com.njoytrip.domain.presigned;

import static java.util.Objects.*;

import java.util.UUID;

import org.springframework.data.annotation.Id;
import org.springframework.data.redis.core.RedisHash;

import com.njoytrip.domain.presigned.enums.Purpose;

@RedisHash(value = "presigned-upload", timeToLive = 900)
public record PresignedKey(
	@Id UUID objectKey,
	Long memberId,
	Purpose purpose,
	FileMetadata fileMetadata
) {
	public PresignedKey {
		requireNonNull(objectKey);
		requireNonNull(memberId);
		requireNonNull(purpose);
		requireNonNull(fileMetadata);
	}

	public static PresignedKey issue(
		Long memberId,
		Purpose purpose,
		FileMetadata fileMetadata
	) {
		return new PresignedKey(UUID.randomUUID(), memberId, purpose, fileMetadata);
	}
}
