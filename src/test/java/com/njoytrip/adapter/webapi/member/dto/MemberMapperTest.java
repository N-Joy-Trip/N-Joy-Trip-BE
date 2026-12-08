package com.njoytrip.adapter.webapi.member.dto;

import static org.assertj.core.api.Assertions.*;
import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import com.njoytrip.adapter.webapi.member.dto.request.MemberOnboardingRequest;
import com.njoytrip.adapter.webapi.member.dto.response.MemberInfoResponse;
import com.njoytrip.domain.member.Member;
import com.njoytrip.domain.member.MemberFixture;
import com.njoytrip.domain.member.Nickname;
import com.njoytrip.domain.member.enums.MemberRole;
import com.njoytrip.domain.member.enums.MemberStatus;

class MemberMapperTest {

	@Test
	void toInfoResponse() {
		Member member = MemberFixture.createMember();
		ReflectionTestUtils.setField(member, "id", 1L);
		member.onboard(new Nickname("경한"));

		MemberInfoResponse response = MemberMapper.toInfoResponse(member);

		assertThat(response.id()).isEqualTo(member.getId());
		assertThat(response.nickname()).isEqualTo("경한");
		assertThat(response.role()).isEqualTo(MemberRole.USER);
		assertThat(response.status()).isEqualTo(MemberStatus.ACTIVATED);
	}

	@Test
	void toInfoResponseWithoutNickname() {
		Member member = MemberFixture.createMember();
		ReflectionTestUtils.setField(member, "id", 1L);

		MemberInfoResponse response = MemberMapper.toInfoResponse(member);

		assertThat(response.id()).isEqualTo(1L);
		assertThat(response.nickname()).isNull();
		assertThat(response.role()).isEqualTo(MemberRole.USER);
		assertThat(response.status()).isEqualTo(MemberStatus.PENDING);
	}
}