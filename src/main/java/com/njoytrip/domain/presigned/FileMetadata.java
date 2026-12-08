package com.njoytrip.domain.presigned;

import java.util.Objects;
import java.util.Set;

import com.njoytrip.domain.common.DomainException;

public record FileMetadata(
	String contentType,
	Long sizeBytes
) {
	private static final Long MAX_SIZE_BYTES = 2L * 1024 * 1024;
	private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
		"image/jpeg", "image/png", "image/webp"
	);

	public FileMetadata {
		Objects.requireNonNull(contentType);
		Objects.requireNonNull(sizeBytes);

		if (!ALLOWED_CONTENT_TYPES.contains(contentType)) {
			throw new DomainException(
				PresignedDomainErrorCode.UPLOAD_CONTENT_TYPE_UNSUPPORTED
			);
		}

		if (sizeBytes <= 0 || sizeBytes > MAX_SIZE_BYTES) {
			throw new DomainException(
				PresignedDomainErrorCode.UPLOAD_FILE_SIZE_INVALID
			);
		}
	}
}
