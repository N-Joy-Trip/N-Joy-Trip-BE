package com.njoytrip.domain.member;

import static java.util.Objects.*;

import com.njoytrip.domain.common.DomainException;
import com.njoytrip.domain.member.enums.Provider;
import com.njoytrip.domain.member.exception.MemberDomainErrorCode;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;

@Embeddable
public record OAuthIdentity(
	@Enumerated(EnumType.STRING)
	@Column(nullable = false)
	Provider provider,

	@Column(name = "provider_id", nullable = false)
	String providerId
) {

	public OAuthIdentity {
		requireNonNull(provider);
		requireNonNull(providerId);

		if (providerId.isBlank() || providerId.length() > 255) {
			throw new DomainException(MemberDomainErrorCode.MEMBER_PROVIDER_ID_INVALID);
		}
	}

}
