package com.njoytrip.domain.member;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.Test;

import com.njoytrip.domain.common.DomainException;
import com.njoytrip.domain.member.exception.MemberDomainErrorCode;

class NicknameTest {
	@Test
	void createNickname() {
		Nickname nickname1 = new Nickname("닉네임");
		Nickname nickname2 = new Nickname("  닉네임  ");
		Nickname nickname3 = new Nickname("Traveler123");
		Nickname nickname4 = new Nickname("여행 친구");
		Nickname nickname5 = new Nickname("travel_user");
		Nickname nickname6 = new Nickname("travel-user");
		Nickname nickname7 = new Nickname("AB");
		Nickname nickname8 = new Nickname("a".repeat(20));

		assertThat(nickname1.value()).isEqualTo("닉네임");
		assertThat(nickname2.value()).isEqualTo("닉네임");
		assertThat(nickname3.value()).isEqualTo("Traveler123");
		assertThat(nickname4.value()).isEqualTo("여행 친구");
		assertThat(nickname5.value()).isEqualTo("travel_user");
		assertThat(nickname6.value()).isEqualTo("travel-user");
		assertThat(nickname7.value()).hasSize(2);
		assertThat(nickname8.value()).hasSize(20);
	}

	@Test
	void createNicknameFail() {
		assertThatThrownBy(() -> new Nickname(""))
			.isInstanceOfSatisfying(DomainException.class, e ->
				assertThat(e.getErrorCode())
					.isEqualTo(MemberDomainErrorCode.MEMBER_NICKNAME_INVALID)
			);

		assertThatThrownBy(() -> new Nickname("   "))
			.isInstanceOfSatisfying(DomainException.class, e ->
				assertThat(e.getErrorCode())
					.isEqualTo(MemberDomainErrorCode.MEMBER_NICKNAME_INVALID)
			);

		assertThatThrownBy(() -> new Nickname(" a "))
			.isInstanceOfSatisfying(DomainException.class, e ->
				assertThat(e.getErrorCode())
					.isEqualTo(MemberDomainErrorCode.MEMBER_NICKNAME_INVALID)
			);

		assertThatThrownBy(() -> new Nickname("a".repeat(21)))
			.isInstanceOfSatisfying(DomainException.class, e ->
				assertThat(e.getErrorCode())
					.isEqualTo(MemberDomainErrorCode.MEMBER_NICKNAME_INVALID)
			);

		assertThatThrownBy(() -> new Nickname("닉네임!"))
			.isInstanceOfSatisfying(DomainException.class, e ->
				assertThat(e.getErrorCode())
					.isEqualTo(MemberDomainErrorCode.MEMBER_NICKNAME_INVALID)
			);

		assertThatThrownBy(() -> new Nickname("여행\t친구"))
			.isInstanceOfSatisfying(DomainException.class, e ->
				assertThat(e.getErrorCode())
					.isEqualTo(MemberDomainErrorCode.MEMBER_NICKNAME_INVALID)
			);

		assertThatThrownBy(() -> new Nickname(null))
			.isInstanceOfSatisfying(DomainException.class, e ->
				assertThat(e.getErrorCode())
					.isEqualTo(MemberDomainErrorCode.MEMBER_NICKNAME_INVALID)
			);
	}

}