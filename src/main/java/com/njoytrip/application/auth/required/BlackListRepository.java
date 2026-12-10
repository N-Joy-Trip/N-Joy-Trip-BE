package com.njoytrip.application.auth.required;

import java.time.Duration;
import java.util.UUID;

public interface BlackListRepository {

	void save(UUID jti, Duration ttl);

	boolean existsByJti(UUID jti);
}
