package com.njoytrip.application.auth.provider;

import java.util.UUID;

import com.njoytrip.application.auth.RefreshToken;
import com.njoytrip.application.auth.TokenClaims;

public interface TokenFinder {

	RefreshToken findByLoginId(UUID loginId);

	TokenClaims verifyAccessToken(String token);

	TokenClaims verifyRefreshToken(String token);
}
