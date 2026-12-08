package com.njoytrip.domain.member;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.njoytrip.domain.common.DomainException;
import com.njoytrip.domain.member.enums.MemberRole;
import com.njoytrip.domain.member.enums.MemberStatus;
import com.njoytrip.domain.common.Image;

class MemberTest {

	OAuthIdentity oAuthIdentity;
	Member member;

	@BeforeEach
	void setUp() {
		oAuthIdentity = MemberFixture.createOAuthIdentity("1234");
		member = MemberFixture.createMember(oAuthIdentity);
	}

	@Test
	void register() {
		assertThat(member.getOauthIdentity().provider()).isEqualTo(oAuthIdentity.provider());
		assertThat(member.getOauthIdentity().providerId()).isEqualTo(oAuthIdentity.providerId());
		assertThat(member.getStatus()).isEqualTo(MemberStatus.PENDING);
		assertThat(member.getRole()).isEqualTo(MemberRole.USER);
		assertThat(member.getNickname()).isNull();
	}

	@Test
	void onboard() {
		Nickname nickname = new Nickname("테스트 닉네임");
		member.onboard(nickname);
		assertThat(member.getNickname()).isEqualTo(nickname);
		assertThat(member.getStatus()).isEqualTo(MemberStatus.ACTIVATED);
	}

	@Test
	void onboardFail() {
		Nickname nickname = new Nickname("테스트 닉네임");
		member.onboard(nickname);

		Nickname otherNickname = new Nickname("테스트 닉네임2");
		assertThatThrownBy(() -> member.onboard(otherNickname))
			.isInstanceOfSatisfying(DomainException.class, e ->
				assertThat(e.getErrorCode())
					.isEqualTo(MemberDomainErrorCode.MEMBER_STATUS_INVALID)
			);
	}

	@Test
	void deactivate() {
		Nickname nickname = new Nickname("테스트 닉네임");
		member.onboard(nickname);

		member.deactivate();

		assertThat(member.getStatus()).isEqualTo(MemberStatus.DEACTIVATED);
	}

	@Test
	void deactivateFail() {
		assertThatThrownBy(() -> member.deactivate())
			.isInstanceOfSatisfying(DomainException.class, e ->
				assertThat(e.getErrorCode())
					.isEqualTo(MemberDomainErrorCode.MEMBER_STATUS_INVALID)
			);

		assertThat(member.getStatus()).isEqualTo(MemberStatus.PENDING);
	}

	@Test
	void updateInfo() {
		Nickname nickname = new Nickname("여행자");

		Image image = new Image("http://example.com/photo.jpg");
		member.onboard(nickname);

		Nickname newNickname = new Nickname("새로운 닉네임");
		member.updateInfo(newNickname, image);

		assertThat(member.getNickname()).isEqualTo(newNickname);
		assertThat(member.getStatus()).isEqualTo(MemberStatus.ACTIVATED);
	}

	@Test
	void updateInfoFail() {
		Nickname nickname = new Nickname("새로운닉네임");
		Image image = new Image("http://example.com/photo.jpg");

		assertThatThrownBy(() -> member.updateInfo(nickname, image))
			.isInstanceOfSatisfying(DomainException.class, e ->
				assertThat(e.getErrorCode())
					.isEqualTo(MemberDomainErrorCode.MEMBER_STATUS_INVALID)
			);
	}

	@Test
	void isActive() {
		assertThat(member.isActive()).isFalse();

		Nickname nickname = new Nickname("테스트 닉네임");
		member.onboard(nickname);

		assertThat(member.isActive()).isTrue();

		member.deactivate();
		assertThat(member.isActive()).isFalse();
	}
}
