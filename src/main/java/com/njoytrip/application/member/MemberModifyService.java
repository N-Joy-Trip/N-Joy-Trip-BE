package com.njoytrip.application.member;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import com.njoytrip.adapter.webapi.member.dto.request.MemberInfoUpdateRequest;
import com.njoytrip.adapter.webapi.member.dto.request.MemberOnboardingRequest;
import com.njoytrip.application.common.BusinessException;
import com.njoytrip.application.member.provider.MemberFinder;
import com.njoytrip.application.member.provider.MemberLifeCycle;
import com.njoytrip.application.member.provider.MemberUpdater;
import com.njoytrip.application.member.required.MemberRepository;
import com.njoytrip.domain.member.Member;
import com.njoytrip.domain.member.Nickname;

import lombok.RequiredArgsConstructor;

@Service
@Validated
@Transactional
@RequiredArgsConstructor
public class MemberModifyService implements MemberLifeCycle, MemberUpdater {

	private final MemberRepository memberRepository;
	private final MemberFinder memberFinder;

	@Override
	public Member onboard(Long memberId, MemberOnboardingRequest memberOnboardingRequest) {
		Nickname nickname = new Nickname(memberOnboardingRequest.nickname());
		validateNicknameChange(nickname);
		Member member = memberFinder.findById(memberId);

		member.onboard(nickname);
		return memberRepository.save(member);
	}

	@Override
	public void deactivate(Long memberId) {
		Member member = memberFinder.findById(memberId);

		member.deactivate();
		memberRepository.save(member);
	}

	@Override
	public Member updateInfo(Long memberId, MemberInfoUpdateRequest memberInfoUpdateRequest) {
		Member member = memberFinder.findById(memberId);

		Nickname nickname = new Nickname(memberInfoUpdateRequest.nickname());
		validateNicknameChange(member, nickname);

		member.updateInfo(nickname);
		return memberRepository.save(member);
	}

	private void validateNicknameChange(Nickname nickname) {
		if (memberRepository.findByNickname(nickname).isPresent()) {
			throw new BusinessException(MemberErrorCode.MEMBER_NICKNAME_ALREADY_EXISTS);
		}
	}

	private void validateNicknameChange(Member member, Nickname nickname) {
		if (nickname.equals(member.getNickname())) {
			throw new BusinessException(MemberErrorCode.MEMBER_NICKNAME_UNCHANGED);
		}

		validateNicknameChange(nickname);
	}

}
