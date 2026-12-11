package com.njoytrip.adapter.webapi.member.dto;

import com.njoytrip.adapter.webapi.member.dto.response.MemberInfoResponse;
import com.njoytrip.domain.member.Member;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class MemberMapper {

	public static MemberInfoResponse toInfoResponse(Member member) {
		return new MemberInfoResponse(
			member.getId(),
			member.getImage() == null ? null : member.getImage().url(),
			member.getNickname() != null ? member.getNickname().value() : null,
			member.getRole(),
			member.getStatus()
		);
	}
}
