package com.njoytrip.application.member;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import com.njoytrip.application.common.BusinessException;
import com.njoytrip.application.member.provider.MemberFinder;
import com.njoytrip.application.member.provider.MemberLifeCycle;
import com.njoytrip.application.member.provider.MemberUpdater;
import com.njoytrip.application.member.required.MemberRepository;
import com.njoytrip.domain.common.Image;
import com.njoytrip.domain.member.Member;
import com.njoytrip.domain.member.Nickname;
import com.njoytrip.domain.member.OAuthIdentity;

import lombok.RequiredArgsConstructor;

@Service
@Validated
@RequiredArgsConstructor
public class MemberModifyService implements MemberLifeCycle, MemberUpdater {

	private final MemberRepository memberRepository;
	private final MemberFinder memberFinder;

	@Override
	@Transactional
	public Member register(OAuthIdentity oAuthIdentity, String nicknameValue) {
		Nickname nickname = new Nickname(nicknameValue);
		validateNicknameChange(nickname);
		Member member = memberRepository.findByOauthIdentity(oAuthIdentity)
			.orElseGet(() -> Member.register(oAuthIdentity));

		member.onboard(nickname);
		return memberRepository.save(member);
	}

	@Override
	@Transactional
	public Member updateInfo(Long memberId, String nicknameValue, String imageUrl) {
		Member member = memberFinder.findById(memberId);

		Nickname nickname = new Nickname(nicknameValue);
		validateNicknameChange(member, nickname);

		Image image = new Image(imageUrl);
		member.updateInfo(nickname, image);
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
