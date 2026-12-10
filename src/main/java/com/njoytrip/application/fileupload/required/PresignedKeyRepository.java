package com.njoytrip.application.fileupload.required;

import java.util.Optional;
import java.util.UUID;

import com.njoytrip.application.fileupload.PresignedKey;

public interface PresignedKeyRepository {

	PresignedKey save(PresignedKey presignedKey);

	Optional<PresignedKey> findByObjectKey(UUID objectKey);

	void deleteByObjectKey(UUID objectKey);
}
