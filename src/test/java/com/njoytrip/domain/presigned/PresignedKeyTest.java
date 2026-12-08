package com.njoytrip.domain.presigned;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.Test;

import com.njoytrip.domain.presigned.enums.Purpose;

class PresignedKeyTest {

	@Test
	void issue() {
		FileMetadata fileMetadata = new FileMetadata("image/webp", 1024L);

		PresignedKey issued = PresignedKey.issue(
			1L, Purpose.MEMBER_PROFILE_IMAGE, fileMetadata
		);
		assertThat(issued.objectKey()).isNotNull();
		assertThat(issued.memberId()).isEqualTo(1L);
		assertThat(issued.purpose()).isEqualTo(Purpose.MEMBER_PROFILE_IMAGE);
		assertThat(issued.fileMetadata()).isEqualTo(fileMetadata);
	}

}