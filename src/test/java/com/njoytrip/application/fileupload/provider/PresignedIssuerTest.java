package com.njoytrip.application.fileupload.provider;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.BDDMockito.*;

import java.net.URI;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import com.njoytrip.application.common.BusinessException;
import com.njoytrip.application.common.CommonErrorCode;
import com.njoytrip.application.member.MemberQueryService;
import com.njoytrip.application.fileupload.PresignedModifyService;
import com.njoytrip.application.fileupload.PresignedQueryService;
import com.njoytrip.application.fileupload.PresignedErrorCode;
import com.njoytrip.application.fileupload.required.PresignedKeyRepository;
import com.njoytrip.application.fileupload.required.PresignedUrlSigner;
import com.njoytrip.domain.member.Member;
import com.njoytrip.domain.member.enums.MemberRole;
import com.njoytrip.application.fileupload.PresignedIssue;
import com.njoytrip.application.fileupload.PresignedKey;
import com.njoytrip.application.fileupload.Purpose;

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
		// given
		URI uploadUrl = URI.create("http://localhost:4566/njoytrip-test/object?X-Amz-Signature=test");

		given(memberQueryService.findById(MEMBER_ID)).willReturn(member);
		given(member.isActive()).willReturn(true);
		given(presignedUrlSigner.signPut(any(PresignedKey.class)))
			.willAnswer(invocation -> new PresignedIssue(invocation.getArgument(0), uploadUrl,
				Map.of("content-type", "image/webp")));

		// when
		var issued = service.issue(MEMBER_ID, Purpose.MEMBER_PROFILE_IMAGE, "image/webp", 1024L);

		// then
		var key = issued.presignedKey();
		assertThat(key.memberId()).isEqualTo(MEMBER_ID);
		assertThat(key.purpose()).isEqualTo(Purpose.MEMBER_PROFILE_IMAGE);
		assertThat(key.contentType()).isEqualTo("image/webp");
		assertThat(key.sizeBytes()).isEqualTo(1024L);
		assertThat(issued.uploadUrl()).isEqualTo(uploadUrl);
		assertThat(issued.headers()).containsEntry("content-type", "image/webp");

		then(presignedUrlSigner).should().signPut(key);
		then(presignedKeyRepository).should().save(key);
	}

	@Test
	void issueFail() {
		// given
		given(memberQueryService.findById(MEMBER_ID)).willReturn(member);
		given(member.isActive()).willReturn(false);

		// when & then
		assertThatThrownBy(() -> service.issue(MEMBER_ID, Purpose.MEMBER_PROFILE_IMAGE, "image/webp", 1024L))
			.isInstanceOf(BusinessException.class);

		then(presignedUrlSigner).shouldHaveNoInteractions();
		then(presignedKeyRepository).shouldHaveNoInteractions();
	}

	@ParameterizedTest
	@EnumSource(value = Purpose.class, names = {"ATTRACTION_IMAGE", "ARTICLE_IMAGE"})
	void rejectUserUploadForAdminPurpose(Purpose purpose) {
		given(memberQueryService.findById(MEMBER_ID)).willReturn(member);
		given(member.isActive()).willReturn(true);
		given(member.getRole()).willReturn(MemberRole.USER);

		assertThatThrownBy(() -> service.issue(MEMBER_ID, purpose, "image/webp", 1024L))
			.isInstanceOfSatisfying(BusinessException.class, exception ->
				assertThat(exception.getErrorCode()).isEqualTo(CommonErrorCode.FORBIDDEN));
		then(presignedUrlSigner).shouldHaveNoInteractions();
		then(presignedKeyRepository).shouldHaveNoInteractions();
	}

	@Test
	void issueAdminUpload() {
		URI uploadUrl = URI.create("http://localhost:4566/njoytrip-test/object");
		given(memberQueryService.findById(MEMBER_ID)).willReturn(member);
		given(member.isActive()).willReturn(true);
		given(member.getRole()).willReturn(MemberRole.ADMIN);
		given(presignedUrlSigner.signPut(any(PresignedKey.class)))
			.willAnswer(invocation -> new PresignedIssue(invocation.getArgument(0), uploadUrl, Map.of()));

		PresignedIssue issued = service.issue(MEMBER_ID, Purpose.ATTRACTION_IMAGE, "image/webp", 1024L);

		assertThat(issued.presignedKey().purpose()).isEqualTo(Purpose.ATTRACTION_IMAGE);
		then(presignedKeyRepository).should().save(issued.presignedKey());
	}

	@Test
	void deleteKey() {
		// given
		PresignedKey key = PresignedKey.issue(MEMBER_ID, Purpose.MEMBER_PROFILE_IMAGE,
			"image/webp", 1024L);
		UUID objectKey = key.objectKey();
		given(presignedQueryService.findPresignedKey(objectKey)).willReturn(key);

		// when
		service.deleteKey(objectKey);

		// then
		then(presignedQueryService).should().findPresignedKey(objectKey);
		then(presignedKeyRepository).should().deleteByObjectKey(objectKey);
	}

	@Test
	void deleteKeyFailWhenKeyIsMissing() {
		// given
		UUID objectKey = UUID.randomUUID();
		given(presignedQueryService.findPresignedKey(objectKey))
			.willThrow(new BusinessException(PresignedErrorCode.PRESIGNED_KEY_NOT_FOUND));

		// when & then
		assertThatThrownBy(() -> service.deleteKey(objectKey))
			.isInstanceOf(BusinessException.class);

		then(presignedKeyRepository).shouldHaveNoInteractions();
	}
}
