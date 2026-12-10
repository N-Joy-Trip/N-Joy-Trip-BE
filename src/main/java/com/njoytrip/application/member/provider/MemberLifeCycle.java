package com.njoytrip.application.member.provider;

import com.njoytrip.domain.member.Member;

public interface MemberLifeCycle {

	Member onboard(Long memberId, String nickname);

	void deactivate(Long memberId);
}
