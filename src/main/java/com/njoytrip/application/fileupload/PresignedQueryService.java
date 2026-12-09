package com.njoytrip.application.fileupload;

import java.util.UUID;

import org.springframework.stereotype.Service;

import com.njoytrip.application.common.BusinessException;
import com.njoytrip.application.fileupload.provider.PresignedFinder;
import com.njoytrip.application.fileupload.required.PresignedKeyRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class PresignedQueryService implements PresignedFinder {

	private final PresignedKeyRepository presignedKeyRepository;

	@Override
	public PresignedKey findPresignedKey(UUID objectKey) {
		return presignedKeyRepository.findByObjectKey(objectKey).orElseThrow(() ->
			new BusinessException(PresignedErrorCode.PRESIGNED_KEY_NOT_FOUND)
		);
	}
}
