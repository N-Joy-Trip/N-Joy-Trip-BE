package com.njoytrip.domain.presigned;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.njoytrip.domain.common.DomainException;

class FileMetadataTest {

	@ParameterizedTest
	@ValueSource(strings = {"image/jpeg", "image/png", "image/webp"})
	void create(String contentType) {
		FileMetadata metadata = new FileMetadata(contentType, 1024L);

		assertThat(metadata.contentType()).isEqualTo(contentType);
		assertThat(metadata.sizeBytes()).isEqualTo(1024L);
	}

	@ParameterizedTest
	@ValueSource(strings = {"", " ", "application/pdf", "image/gif"})
	void createFailByContentType(String contentType) {
		assertThatThrownBy(() -> new FileMetadata(contentType, 1024L))
			.isInstanceOf(DomainException.class);
	}

	@ParameterizedTest
	@ValueSource(longs = {-1L, 0L, 2L * 1024 * 1024 + 1L})
	void createFailByByteSizes(Long sizeBytes) {
		assertThatThrownBy(() -> new FileMetadata("image/webp", sizeBytes))
			.isInstanceOf(DomainException.class);
	}
}