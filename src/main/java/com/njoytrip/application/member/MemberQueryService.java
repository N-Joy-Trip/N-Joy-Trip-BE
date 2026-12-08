package com.njoytrip.application.member;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.njoytrip.application.common.BusinessException;
import com.njoytrip.application.member.provider.MemberFinder;
import com.njoytrip.application.member.required.MemberRepository;
import com.njoytrip.domain.member.Member;
import com.njoytrip.domain.member.Nickname;
import com.njoytrip.domain.member.OAuthIdentity;

import lombok.RequiredArgsConstructor;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class MemberQueryService implements MemberFinder {

	private final MemberRepository memberRepository;

	@Override
	public Member findById(Long memberId) {
		return memberRepository.findById(memberId).orElseThrow(() ->
			new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND));
	}

}
