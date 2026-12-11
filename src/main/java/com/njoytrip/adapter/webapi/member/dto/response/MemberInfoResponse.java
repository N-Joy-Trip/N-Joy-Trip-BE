package com.njoytrip.adapter.webapi.member.dto.response;

import com.njoytrip.domain.member.enums.MemberRole;
import com.njoytrip.domain.member.enums.MemberStatus;

public record MemberInfoResponse(
	Long id,
	String imageUrl,
	String nickname,
	MemberRole role,
	MemberStatus status
) {
}
