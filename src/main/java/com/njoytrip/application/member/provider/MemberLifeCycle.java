package com.njoytrip.application.member.provider;

import com.njoytrip.adapter.webapi.member.dto.request.MemberOnboardingRequest;
import com.njoytrip.domain.member.Member;

public interface MemberLifeCycle {

	Member onboard(Long memberId, MemberOnboardingRequest memberOnboardingRequest);

	void deactivate(Long memberId);
}
