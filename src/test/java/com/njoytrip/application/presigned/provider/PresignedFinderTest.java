package com.njoytrip.application.presigned.provider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import java.util.Optional;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.njoytrip.application.common.BusinessException;
import com.njoytrip.application.presigned.PresignedQueryService;
import com.njoytrip.application.presigned.required.PresignedKeyRepository;
import com.njoytrip.domain.presigned.FileMetadata;
import com.njoytrip.domain.presigned.PresignedKey;
import com.njoytrip.domain.presigned.enums.Purpose;

@ExtendWith(MockitoExtension.class)
class PresignedFinderTest {

	@Mock
	private PresignedKeyRepository presignedKeyRepository;

	@InjectMocks
	private PresignedQueryService service;

	@Test
	void findByObjectKey() {
		PresignedKey presignedKey = PresignedKey.issue(
			1L,
			Purpose.MEMBER_PROFILE_IMAGE,
			new FileMetadata("image/webp", 1024L)
		);
		UUID objectKey = presignedKey.objectKey();
		given(presignedKeyRepository.findByObjectKey(objectKey))
			.willReturn(Optional.of(presignedKey));

		PresignedKey result = service.findPresignedKey(objectKey);

		assertThat(result).isEqualTo(presignedKey);
		then(presignedKeyRepository).should().findByObjectKey(objectKey);
	}

	@Test
	void findByObjectKeyFail() {
		UUID objectKey = UUID.randomUUID();
		given(presignedKeyRepository.findByObjectKey(objectKey))
			.willReturn(Optional.empty());

		assertThatThrownBy(() -> service.findPresignedKey(objectKey))
			.isInstanceOf(BusinessException.class);
	}
}