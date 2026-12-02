package com.njoytrip.domain.member;

import java.util.regex.Pattern;

import com.njoytrip.domain.common.DomainException;
import com.njoytrip.domain.member.exception.MemberDomainErrorCode;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public record Nickname(@Column(name = "nickname", length = 30) String value) {
	private static final Pattern PATTERN =
		Pattern.compile("[가-힣a-zA-Z0-9 _-]{2,20}");

	public Nickname {
		if (value == null) {
			throw new DomainException(MemberDomainErrorCode.MEMBER_NICKNAME_INVALID);
		}

		value = value.strip();
		if (!PATTERN.matcher(value).matches()) {
			throw new DomainException(MemberDomainErrorCode.MEMBER_NICKNAME_INVALID);
		}
	}
}
