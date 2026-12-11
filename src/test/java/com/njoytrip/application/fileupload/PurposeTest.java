package com.njoytrip.application.fileupload;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import com.njoytrip.domain.member.enums.MemberRole;

class PurposeTest {

	@ParameterizedTest
	@CsvSource({
		"MEMBER_PROFILE_IMAGE, USER, true",
		"MEMBER_PROFILE_IMAGE, ADMIN, true",
		"ATTRACTION_IMAGE, USER, false",
		"ATTRACTION_IMAGE, ADMIN, true",
		"ARTICLE_IMAGE, USER, false",
		"ARTICLE_IMAGE, ADMIN, true"
	})
	void canUploadByPurposeAndRole(Purpose purpose, MemberRole role, boolean expected) {
		assertThat(Purpose.canUpload(purpose, role)).isEqualTo(expected);
	}
}
