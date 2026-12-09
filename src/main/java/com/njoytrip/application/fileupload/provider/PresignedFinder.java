package com.njoytrip.application.fileupload.provider;

import java.util.UUID;

import com.njoytrip.application.fileupload.PresignedKey;

public interface PresignedFinder {
	PresignedKey findPresignedKey(UUID objectKey);
}
