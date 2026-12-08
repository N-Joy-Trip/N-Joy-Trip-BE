package com.njoytrip.application.presigned.provider;

import java.util.UUID;

import com.njoytrip.domain.presigned.PresignedKey;

public interface PresignedFinder {
	PresignedKey findPresignedKey(UUID objectKey);
}
