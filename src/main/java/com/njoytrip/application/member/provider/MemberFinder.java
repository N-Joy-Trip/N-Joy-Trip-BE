package com.njoytrip.application.member.provider;

import com.njoytrip.domain.member.Member;
import com.njoytrip.domain.member.OAuthIdentity;

import org.jspecify.annotations.Nullable;

public interface MemberFinder {
	Member findById(Long memberId);

	@Nullable Member findByOAuthIdentity(OAuthIdentity oAuthIdentity);
}
