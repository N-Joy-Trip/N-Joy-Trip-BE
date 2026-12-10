package com.njoytrip.application.auth;

import java.time.Instant;
import java.util.UUID;

public record TokenClaims(UUID loginId, Long memberId, UUID tokenId, Instant expiresAt) {
}
