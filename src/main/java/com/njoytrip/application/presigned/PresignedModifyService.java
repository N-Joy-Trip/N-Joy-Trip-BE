package com.njoytrip.application.presigned;

import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.validation.annotation.Validated;

import com.njoytrip.application.common.BusinessException;
import com.njoytrip.application.member.MemberErrorCode;
import com.njoytrip.application.member.MemberQueryService;
import com.njoytrip.application.presigned.provider.PresignedIssuer;
import com.njoytrip.application.presigned.required.PresignedKeyRepository;
import com.njoytrip.application.presigned.required.PresignedUrl;
import com.njoytrip.application.presigned.required.PresignedUrlSigner;
import com.njoytrip.domain.member.Member;
import com.njoytrip.domain.presigned.FileMetadata;
import com.njoytrip.domain.presigned.PresignedKey;
import com.njoytrip.domain.presigned.enums.Purpose;

import lombok.RequiredArgsConstructor;

@Service
@Validated
@RequiredArgsConstructor
public class PresignedModifyService implements PresignedIssuer {

	private final PresignedUrlSigner presignedUrlSigner;
	private final PresignedKeyRepository presignedKeyRepository;
	private final MemberQueryService memberQueryService;
	private final PresignedQueryService presignedQueryService;

	@Override
	public PresignedIssue issue(Long memberId, Purpose purpose, String contentType, Long sizeBytes) {
		Member member = memberQueryService.findById(memberId);

		validateMemberStatus(member);

		FileMetadata fileMetadata = new FileMetadata(contentType, sizeBytes);
		PresignedKey presignedKey = PresignedKey.issue(memberId, purpose, fileMetadata);

		PresignedUrl presignedUrl = presignedUrlSigner.signPut(presignedKey.objectKey().toString(),
			fileMetadata.contentType());

		presignedKeyRepository.save(presignedKey);
		return new PresignedIssue(presignedKey, presignedUrl);
	}

	private void validateMemberStatus(Member member) {
		if (!member.isActive()) {
			throw new BusinessException(MemberErrorCode.MEMBER_STATE_INVALID);
		}
	}

	public void deleteKey(UUID objectKey) {
		presignedQueryService.findPresignedKey(objectKey);
		presignedKeyRepository.deleteByObjectKey(objectKey);
	}
}
