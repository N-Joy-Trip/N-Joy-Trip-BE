package com.njoytrip.application.fileupload;

import java.util.Objects;
import java.util.UUID;

import org.springframework.stereotype.Service;

import com.njoytrip.application.common.BusinessException;
import com.njoytrip.application.common.CommonErrorCode;
import com.njoytrip.application.member.MemberErrorCode;
import com.njoytrip.application.member.MemberQueryService;
import com.njoytrip.application.fileupload.provider.PresignedIssuer;
import com.njoytrip.application.fileupload.required.PresignedKeyRepository;
import com.njoytrip.application.fileupload.required.PresignedUrlSigner;
import com.njoytrip.domain.member.Member;

import lombok.RequiredArgsConstructor;

@Service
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
		validateAuth(member, purpose);

		PresignedKey presignedKey = PresignedKey.issue(memberId, purpose, contentType, sizeBytes);
		PresignedIssue presignedIssue = presignedUrlSigner.signPut(presignedKey);

		presignedKeyRepository.save(presignedKey);
		return presignedIssue;
	}

	private void validateMemberStatus(Member member) {
		if (!member.isActive()) {
			throw new BusinessException(MemberErrorCode.MEMBER_STATE_INVALID);
		}
	}

	private void validateAuth(Member member, Purpose purpose) {
		if (!Purpose.canUpload(purpose, member.getRole())) {
			throw new BusinessException(CommonErrorCode.FORBIDDEN);
		}
	}

	public void deleteKey(UUID objectKey) {
		presignedQueryService.findPresignedKey(objectKey);
		presignedKeyRepository.deleteByObjectKey(objectKey);
	}
}
