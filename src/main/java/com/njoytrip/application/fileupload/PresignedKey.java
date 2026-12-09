package com.njoytrip.application.fileupload;

import static java.util.Objects.*;

import java.util.Set;
import java.util.UUID;

import com.njoytrip.application.common.BusinessException;

public record PresignedKey(
	UUID objectKey,
	Long memberId,
	Purpose purpose,
	String contentType,
	Long sizeBytes
) {
	private static final long MAX_SIZE_BYTES = 2L * 1024 * 1024;
	private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
		"image/jpeg", "image/png", "image/webp");

	public PresignedKey {
		requireNonNull(objectKey);
		requireNonNull(memberId);
		requireNonNull(purpose);
		requireNonNull(contentType);
		requireNonNull(sizeBytes);

		if (!ALLOWED_CONTENT_TYPES.contains(contentType)) {
			throw new BusinessException(PresignedErrorCode.UPLOAD_CONTENT_TYPE_UNSUPPORTED);
		}
		if (sizeBytes <= 0 || sizeBytes > MAX_SIZE_BYTES) {
			throw new BusinessException(PresignedErrorCode.UPLOAD_FILE_SIZE_INVALID);
		}
	}

	public static PresignedKey issue(
		Long memberId,
		Purpose purpose,
		String contentType,
		Long sizeBytes
	) {
		return new PresignedKey(UUID.randomUUID(), memberId, purpose, contentType, sizeBytes);
	}
}
