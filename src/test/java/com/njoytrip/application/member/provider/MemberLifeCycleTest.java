package com.njoytrip.application.member.provider;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

import com.njoytrip.NJoyTripTestConfiguration;
import com.njoytrip.adapter.webapi.member.dto.request.MemberOnboardingRequest;
import com.njoytrip.application.common.BusinessException;
import com.njoytrip.application.member.MemberErrorCode;
import com.njoytrip.application.member.required.MemberRepository;
import com.njoytrip.domain.member.Member;
import com.njoytrip.domain.member.MemberFixture;
import com.njoytrip.domain.member.OAuthIdentity;
import com.njoytrip.domain.member.enums.MemberStatus;
import com.njoytrip.domain.member.enums.Provider;

import jakarta.persistence.EntityManager;

@SpringBootTest
@Transactional
@Import(NJoyTripTestConfiguration.class)
class MemberLifeCycleTest {
	@Autowired
	MemberRepository memberRepository;

	@Autowired
	EntityManager entityManager;

	@Autowired
	MemberLifeCycle memberLifeCycle;


	Member member;

	@BeforeEach
	void setUp() {
		member = MemberFixture.createMember();
		memberRepository.save(member);
		entityManager.flush();
		entityManager.clear();
	}

	@Test
	void register() {
		OAuthIdentity oAuthIdentity = MemberFixture.createOAuthIdentity("123");
		assertThat(memberRepository.findByOauthIdentity(oAuthIdentity)).isEmpty();

		Member saved = memberLifeCycle.register(oAuthIdentity, "새 여행자");

		entityManager.flush();
		entityManager.clear();

		assertThat(oAuthIdentity.providerId()).isEqualTo(saved.getOauthIdentity().providerId());
		assertThat(saved.getId()).isNotNull();
		assertThat(saved.getStatus()).isEqualTo(MemberStatus.ACTIVATED);
		assertThat(memberRepository.findByOauthIdentity(oAuthIdentity)).contains(saved);
	}

	@Test
	void onboard() {
		MemberOnboardingRequest request = new MemberOnboardingRequest("경한");

		memberLifeCycle.register(member.getOauthIdentity(), request.nickname());
		entityManager.flush();
		entityManager.clear();

		Member found = memberRepository.findById(member.getId()).orElseThrow();

		assertThat(found.getNickname().value()).isEqualTo(request.nickname());
		assertThat(found.getStatus()).isEqualTo(MemberStatus.ACTIVATED);
	}

	@Test
	void duplicateNicknameFail() {
		MemberOnboardingRequest request = new MemberOnboardingRequest("경한");

		memberLifeCycle.register(member.getOauthIdentity(), request.nickname());

		Member other = MemberFixture.createMember(new OAuthIdentity(Provider.GOOGLE, "5678"));

		memberRepository.save(other);
		entityManager.flush();
		entityManager.clear();

		assertThatThrownBy(() -> memberLifeCycle.register(other.getOauthIdentity(), request.nickname()))
			.isInstanceOfSatisfying(BusinessException.class, e ->
				assertThat(e.getErrorCode())
					.isEqualTo(MemberErrorCode.MEMBER_NICKNAME_ALREADY_EXISTS)
			);
	}

}
