package com.njoytrip.domain.member;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.Test;

import com.njoytrip.domain.common.DomainException;
import com.njoytrip.domain.member.enums.Provider;
import com.njoytrip.domain.member.exception.MemberDomainErrorCode;

class OAuthIdentityTest {

	@Test
	void create() {
		OAuthIdentity identity = new OAuthIdentity(
			Provider.GOOGLE, "12345"
		);
		assertThat(identity.provider()).isEqualTo(Provider.GOOGLE);
		assertThat(identity.providerId()).isEqualTo("12345");
	}

	@Test
	void providerIdEmptyFail() {
		assertThatThrownBy(() -> new OAuthIdentity(Provider.GOOGLE, ""))
			.isInstanceOfSatisfying(DomainException.class, e ->
				assertThat(e.getErrorCode())
					.isEqualTo(MemberDomainErrorCode.MEMBER_PROVIDER_ID_INVALID)
			);
	}

	@Test
	void providerIdBlankFail() {
		assertThatThrownBy(() -> new OAuthIdentity(Provider.GOOGLE, "   "))
			.isInstanceOfSatisfying(DomainException.class, e ->
				assertThat(e.getErrorCode())
					.isEqualTo(MemberDomainErrorCode.MEMBER_PROVIDER_ID_INVALID)
			);
	}

	@Test
	void providerIdLengthFail() {
		assertThatThrownBy(() ->
			new OAuthIdentity(Provider.GOOGLE, "a".repeat(256))
		)
			.isInstanceOfSatisfying(DomainException.class, e ->
				assertThat(e.getErrorCode())
					.isEqualTo(MemberDomainErrorCode.MEMBER_PROVIDER_ID_INVALID)
			);
	}

}