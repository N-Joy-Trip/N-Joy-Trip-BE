package com.njoytrip.application.member.provider;

import com.njoytrip.domain.member.Member;

public interface MemberFinder {
	Member findById(Long memberId);
}
