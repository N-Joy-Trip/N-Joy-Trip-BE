package com.njoytrip.application.fileupload;

import com.njoytrip.domain.member.enums.MemberRole;

public enum Purpose {
	MEMBER_PROFILE_IMAGE, ATTRACTION_IMAGE, ARTICLE_IMAGE;

	public static boolean canUpload(Purpose purpose, MemberRole role) {
		return switch (purpose) {
			case MEMBER_PROFILE_IMAGE -> true;
			case ATTRACTION_IMAGE, ARTICLE_IMAGE -> role == MemberRole.ADMIN;
		};
	}

}
