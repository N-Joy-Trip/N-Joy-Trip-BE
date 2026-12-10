package com.njoytrip.application.fileupload;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import com.njoytrip.application.common.BusinessException;

class PresignedKeyTest {

	@Test
	void issue() {
		PresignedKey issued = PresignedKey.issue(
			1L, Purpose.MEMBER_PROFILE_IMAGE, "image/webp", 1024L
		);

		assertThat(issued.objectKey()).isNotNull();
		assertThat(issued.memberId()).isEqualTo(1L);
		assertThat(issued.purpose()).isEqualTo(Purpose.MEMBER_PROFILE_IMAGE);
		assertThat(issued.contentType()).isEqualTo("image/webp");
		assertThat(issued.sizeBytes()).isEqualTo(1024L);
	}

	@ParameterizedTest
	@ValueSource(strings = {"image/jpeg", "image/png", "image/webp"})
	void issueWithSupportedContentType(String contentType) {
		PresignedKey issued = PresignedKey.issue(1L, Purpose.MEMBER_PROFILE_IMAGE,
			contentType, 1024L);

		assertThat(issued.contentType()).isEqualTo(contentType);
	}

	@ParameterizedTest
	@ValueSource(strings = {"", " ", "application/pdf", "image/gif"})
	void rejectUnsupportedContentType(String contentType) {
		assertThatThrownBy(() -> PresignedKey.issue(1L, Purpose.MEMBER_PROFILE_IMAGE,
			contentType, 1024L))
			.isInstanceOf(BusinessException.class);
	}

	@ParameterizedTest
	@ValueSource(longs = {-1L, 0L, 2L * 1024 * 1024 + 1L})
	void rejectInvalidSize(long sizeBytes) {
		assertThatThrownBy(() -> PresignedKey.issue(1L, Purpose.MEMBER_PROFILE_IMAGE,
			"image/webp", sizeBytes))
			.isInstanceOf(BusinessException.class);
	}
}
