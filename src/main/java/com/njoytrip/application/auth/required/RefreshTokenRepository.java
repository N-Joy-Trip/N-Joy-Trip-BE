package com.njoytrip.application.auth.required;

import java.util.Optional;
import java.util.UUID;

import com.njoytrip.application.auth.RefreshToken;

public interface RefreshTokenRepository {

	void save(RefreshToken refreshToken);

	Optional<RefreshToken> findByLoginId(UUID loginId);

	boolean replaceIfMatches(UUID loginId, String expectedHash, RefreshToken replacement);

	void deleteByLoginId(UUID loginId);
}
