package com.njoytrip.application.auth.provider;

import com.njoytrip.application.auth.TokenPair;

public interface TokenLifeCycle {
	TokenPair issue(Long memberId);

	TokenPair completeOnboarding(String providerId, String nickname);

	TokenPair reissue(String accessToken, String refreshToken);

	void logout(String accessToken, String refreshToken);

}
