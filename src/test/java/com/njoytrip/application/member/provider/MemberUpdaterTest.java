package com.njoytrip.application.member.provider;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

import com.njoytrip.NJoyTripTestConfiguration;
import com.njoytrip.adapter.webapi.member.dto.request.MemberInfoUpdateRequest;
import com.njoytrip.application.common.BusinessException;
import com.njoytrip.application.member.MemberErrorCode;
import com.njoytrip.application.member.required.MemberRepository;
import com.njoytrip.domain.member.Member;
import com.njoytrip.domain.member.MemberFixture;
import com.njoytrip.domain.member.OAuthIdentity;
import com.njoytrip.domain.member.enums.MemberStatus;

import jakarta.persistence.EntityManager;

@SpringBootTest
@Transactional
@Import(NJoyTripTestConfiguration.class)
class MemberUpdaterTest {
	@Autowired
	MemberRepository memberRepository;

	@Autowired
	EntityManager entityManager;

	@Autowired
	MemberUpdater memberUpdater;

	Member member;
	@Autowired
	private MemberLifeCycle memberLifeCycle;

	@BeforeEach
	void setUp() {
		member = MemberFixture.createMember();
		memberRepository.save(member);
		memberLifeCycle.onboard(member.getId(), "원석");
		entityManager.flush();
		entityManager.clear();
	}

	@Test
	void updateInfo() {
		MemberInfoUpdateRequest request = new MemberInfoUpdateRequest("경한", "http://example.com/photo.jpg");

		memberUpdater.updateInfo(member.getId(), request.nickname(), request.imageUrl());
		entityManager.flush();
		entityManager.clear();

		Member found = memberRepository.findById(member.getId()).orElseThrow();

		assertThat(found.getNickname().value()).isEqualTo(request.nickname());
		assertThat(found.getImage().url()).isEqualTo(request.imageUrl());
		assertThat(found.getStatus()).isEqualTo(MemberStatus.ACTIVATED);
	}

	@Test
	void duplicateNicknameFail() {
		MemberInfoUpdateRequest request1 = new MemberInfoUpdateRequest("원석", "http://example.com/photo.jpg");

		assertThatThrownBy(() -> memberUpdater.updateInfo(member.getId(), request1.nickname(), request1.imageUrl()))
			.isInstanceOfSatisfying(BusinessException.class, e ->
				assertThat(e.getErrorCode())
					.isEqualTo(MemberErrorCode.MEMBER_NICKNAME_UNCHANGED)
			);

		OAuthIdentity oAuthIdentity = MemberFixture.createOAuthIdentity("구글id");
		Member other = MemberFixture.createMember(oAuthIdentity);
		memberRepository.save(other);
		memberLifeCycle.onboard(other.getId(), "경한");

		MemberInfoUpdateRequest request2 = new MemberInfoUpdateRequest("원석", "http://example.com/photo.jpg");

		entityManager.flush();
		entityManager.clear();

		assertThatThrownBy(() -> memberUpdater.updateInfo(other.getId(), request2.nickname(), request2.imageUrl()))
			.isInstanceOfSatisfying(BusinessException.class, e ->
				assertThat(e.getErrorCode())
					.isEqualTo(MemberErrorCode.MEMBER_NICKNAME_ALREADY_EXISTS)
			);
	}
}
