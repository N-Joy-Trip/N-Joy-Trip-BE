package com.njoytrip.domain.member;

import static java.util.Objects.*;
import static org.springframework.util.Assert.*;

import com.njoytrip.domain.BaseEntity;
import com.njoytrip.domain.common.DomainException;
import com.njoytrip.domain.member.enums.MemberRole;
import com.njoytrip.domain.member.enums.MemberStatus;
import com.njoytrip.domain.member.exception.MemberDomainErrorCode;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@Table(name = "member", uniqueConstraints = {
	@UniqueConstraint(
		name = "uk_member_provider",
		columnNames = {"provider", "provider_id"}
	),
	@UniqueConstraint(
		name = "uk_member_nickname",
		columnNames = {"nickname"}
	)
})
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Member extends BaseEntity {

	@Embedded
	private OAuthIdentity oauthIdentity;

	@Embedded
	private Nickname nickname;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private MemberStatus status;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 20)
	private MemberRole role;

	public static Member register(OAuthIdentity oauthIdentity) {
		Member member = new Member();
		member.oauthIdentity = requireNonNull(oauthIdentity);
		member.status = requireNonNull(MemberStatus.PENDING);
		member.role = requireNonNull(MemberRole.USER);
		return member;
	}

	public void onboard(Nickname nickname) {
		if (status != MemberStatus.PENDING) {
			throw new DomainException(MemberDomainErrorCode.MEMBER_STATUS_INVALID);
		}

		this.nickname = requireNonNull(nickname);
		this.status = MemberStatus.ACTIVATED;
	}

	public void deactivate() {
		if (status != MemberStatus.ACTIVATED) {
			throw new DomainException(MemberDomainErrorCode.MEMBER_STATUS_INVALID);
		}

		this.status = MemberStatus.DEACTIVATED;
	}

	public void updateInfo(Nickname nickname) {
		if (status != MemberStatus.ACTIVATED) {
			throw new DomainException(MemberDomainErrorCode.MEMBER_STATUS_INVALID);
		}

		this.nickname = requireNonNull(nickname);
	}

}
