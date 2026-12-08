package com.njoytrip.application.member.provider;

import com.njoytrip.adapter.webapi.member.dto.request.MemberInfoUpdateRequest;
import com.njoytrip.domain.member.Member;

public interface MemberUpdater {
	Member updateInfo(Long memberId, MemberInfoUpdateRequest memberInfoUpdateRequest);
}
