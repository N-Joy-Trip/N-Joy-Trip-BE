package com.njoytrip.application.member.provider;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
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
		memberLifeCycle.register(member.getOauthIdentity(), "원석");
		entityManager.flush();
		entityManager.clear();
	}

	@Test
	void updateNicknameAndImage() {
		memberUpdater.updateInfo(member.getId(), "경한", "http://example.com/photo.jpg");

		Member found = reloadMember();
		assertThat(found.getNickname().value()).isEqualTo("경한");
		assertThat(found.getImage().url()).isEqualTo("http://example.com/photo.jpg");
	}

	@Test
	void keepImageWhenUrlIsNull() {
		memberUpdater.updateInfo(member.getId(), "원석", "http://example.com/old.jpg");
		memberUpdater.updateInfo(member.getId(), "경한", null);

		Member found = reloadMember();
		assertThat(found.getNickname().value()).isEqualTo("경한");
		assertThat(found.getImage().url()).isEqualTo("http://example.com/old.jpg");
	}

	@Test
	void updateImageWithSameNickname() {
		memberUpdater.updateInfo(member.getId(), "원석", "http://example.com/photo.jpg");

		Member found = reloadMember();
		assertThat(found.getNickname().value()).isEqualTo("원석");
		assertThat(found.getImage().url()).isEqualTo("http://example.com/photo.jpg");
	}

	@Test
	void duplicateNicknameFail() {
		OAuthIdentity oAuthIdentity = MemberFixture.createOAuthIdentity("구글id");
		Member other = MemberFixture.createMember(oAuthIdentity);
		memberRepository.save(other);
		memberLifeCycle.register(other.getOauthIdentity(), "경한");
		entityManager.flush();
		entityManager.clear();

		assertThatThrownBy(() -> memberUpdater.updateInfo(other.getId(), "원석", "http://example.com/photo.jpg"))
			.isInstanceOfSatisfying(BusinessException.class, e ->
				assertThat(e.getErrorCode()).isEqualTo(MemberErrorCode.MEMBER_NICKNAME_ALREADY_EXISTS));
	}

	private Member reloadMember() {
		entityManager.flush();
		entityManager.clear();
		return memberRepository.findById(member.getId()).orElseThrow();
	}
}
