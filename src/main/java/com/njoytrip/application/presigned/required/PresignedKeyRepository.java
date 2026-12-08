package com.njoytrip.application.presigned.required;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.repository.Repository;

import com.njoytrip.domain.presigned.PresignedKey;

public interface PresignedKeyRepository extends Repository<PresignedKey, UUID> {

	PresignedKey save(PresignedKey presignedKey);

	Optional<PresignedKey> findByObjectKey(UUID objectKey);

	void deleteByObjectKey(UUID objectKey);
}
