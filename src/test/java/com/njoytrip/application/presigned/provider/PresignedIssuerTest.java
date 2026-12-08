package com.njoytrip.application.presigned.provider;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.BDDMockito.*;

import java.net.URI;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.njoytrip.application.common.BusinessException;
import com.njoytrip.application.member.MemberQueryService;
import com.njoytrip.application.presigned.PresignedModifyService;
import com.njoytrip.application.presigned.PresignedQueryService;
import com.njoytrip.application.presigned.PresignedErrorCode;
import com.njoytrip.application.presigned.required.PresignedKeyRepository;
import com.njoytrip.application.presigned.required.PresignedUrl;
import com.njoytrip.application.presigned.required.PresignedUrlSigner;
import com.njoytrip.domain.member.Member;
import com.njoytrip.domain.presigned.FileMetadata;
import com.njoytrip.domain.presigned.PresignedKey;
import com.njoytrip.domain.presigned.enums.Purpose;

@ExtendWith(MockitoExtension.class)
class PresignedIssuerTest {

	private static final long MEMBER_ID = 1L;

	@Mock
	private PresignedKeyRepository presignedKeyRepository;

	@Mock
	private MemberQueryService memberQueryService;

	@Mock
	private PresignedUrlSigner presignedUrlSigner;

	@Mock
	private PresignedQueryService presignedQueryService;

	@Mock
	private Member member;

	@InjectMocks
	private PresignedModifyService service;

	@Test
	void issue() {
		var signed = new PresignedUrl(
			URI.create("http://localhost:4566/njoytrip-test/object?X-Amz-Signature=test"),
			Map.of("content-type", "image/webp")
		);

		given(memberQueryService.findById(MEMBER_ID)).willReturn(member);
		given(member.isActive()).willReturn(true);
		given(presignedUrlSigner.signPut(anyString(), eq("image/webp")))
			.willReturn(signed);
		var issued = service.issue(MEMBER_ID, Purpose.MEMBER_PROFILE_IMAGE, "image/webp", 1024L);

		var key = issued.presignedKey();
		assertThat(key.memberId()).isEqualTo(MEMBER_ID);
		assertThat(key.purpose()).isEqualTo(Purpose.MEMBER_PROFILE_IMAGE);
		assertThat(key.fileMetadata()).isEqualTo(new FileMetadata("image/webp", 1024L));
		assertThat(issued.presignedUrl()).isEqualTo(signed);

		then(presignedUrlSigner).should().signPut(key.objectKey().toString(), "image/webp");
		then(presignedKeyRepository).should().save(key);
	}

	@Test
	void issueFail() {
		given(memberQueryService.findById(MEMBER_ID)).willReturn(member);
		given(member.isActive()).willReturn(false);

		assertThatThrownBy(() -> service.issue(MEMBER_ID, Purpose.MEMBER_PROFILE_IMAGE, "image/webp", 1024L))
			.isInstanceOf(BusinessException.class);

		then(presignedUrlSigner).shouldHaveNoInteractions();
		then(presignedKeyRepository).shouldHaveNoInteractions();
	}

	@Test
	void deleteKey() {
		PresignedKey key = PresignedKey.issue(MEMBER_ID, Purpose.MEMBER_PROFILE_IMAGE,
			new FileMetadata("image/webp", 1024L));
		UUID objectKey = key.objectKey();
		given(presignedQueryService.findPresignedKey(objectKey)).willReturn(key);

		service.deleteKey(objectKey);

		then(presignedQueryService).should().findPresignedKey(objectKey);
		then(presignedKeyRepository).should().deleteByObjectKey(objectKey);
	}

	@Test
	void deleteKeyFailWhenKeyIsMissing() {
		UUID objectKey = UUID.randomUUID();
		given(presignedQueryService.findPresignedKey(objectKey))
			.willThrow(new BusinessException(PresignedErrorCode.PRESIGNED_KEY_NOT_FOUND));

		assertThatThrownBy(() -> service.deleteKey(objectKey))
			.isInstanceOf(BusinessException.class);

		then(presignedKeyRepository).shouldHaveNoInteractions();
	}
}
