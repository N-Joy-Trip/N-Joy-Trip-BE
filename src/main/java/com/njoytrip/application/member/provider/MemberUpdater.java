package com.njoytrip.application.member.provider;

import com.njoytrip.domain.member.Member;

public interface MemberUpdater {
	Member updateInfo(Long memberId, String nickname, String imageUrl);
}
