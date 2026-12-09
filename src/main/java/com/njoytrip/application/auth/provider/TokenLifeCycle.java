package com.njoytrip.application.auth.provider;

import com.njoytrip.application.auth.TokenPair;

public interface TokenLifeCycle {
	TokenPair issue(Long memberId);

	void logout(String accessToken, String refreshToken);
}
