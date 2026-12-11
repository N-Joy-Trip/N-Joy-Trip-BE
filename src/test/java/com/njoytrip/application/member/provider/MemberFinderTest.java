package com.njoytrip.application.member.provider;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

import com.njoytrip.NJoyTripTestConfiguration;
import com.njoytrip.application.common.BusinessException;
import com.njoytrip.application.member.MemberErrorCode;
import com.njoytrip.application.member.required.MemberRepository;
import com.njoytrip.domain.member.Member;
import com.njoytrip.domain.member.MemberFixture;
import com.njoytrip.domain.member.OAuthIdentity;
import com.njoytrip.domain.member.enums.Provider;

import jakarta.persistence.EntityManager;

@SpringBootTest
@Transactional
@Import(NJoyTripTestConfiguration.class)
class MemberFinderTest {

	@Autowired
	MemberRepository memberRepository;

	@Autowired
	EntityManager entityManager;

	@Autowired
	MemberFinder memberFinder;

	@Test
	void findByMemberId() {
		Member member = MemberFixture.createMember();
		memberRepository.save(member);

		entityManager.flush();
		entityManager.clear();

		Member found = memberFinder.findById(member.getId());
		assertThat(found.getId()).isEqualTo(member.getId());
	}

	@Test
	void findByMemberIdFail() {
		assertThatThrownBy(() -> memberFinder.findById(999L))
			.isInstanceOfSatisfying(BusinessException.class, e ->
				assertThat(e.getErrorCode())
					.isEqualTo(MemberErrorCode.MEMBER_NOT_FOUND)
			);
	}

	@Test
	void findByOAuthIdentity() {
		Member member = MemberFixture.createMember();
		memberRepository.save(member);

		entityManager.flush();
		entityManager.clear();

		Member found = memberFinder.findByOAuthIdentity(member.getOauthIdentity());
		assertThat(found).isNotNull();
		assertThat(found.getId()).isEqualTo(member.getId());
	}

	@Test
	void findByOAuthIdentityFail() {
		OAuthIdentity oAuthIdentity = MemberFixture.createOAuthIdentity("missing");

		assertThat(memberFinder.findByOAuthIdentity(oAuthIdentity)).isNull();
	}

}
