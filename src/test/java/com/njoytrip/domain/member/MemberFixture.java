package com.njoytrip.domain.member;

import com.njoytrip.domain.member.enums.Provider;

public class MemberFixture {

	public static OAuthIdentity createOAuthIdentity(String providerId) {
		return new OAuthIdentity(Provider.GOOGLE, providerId);
	}

	public static Member createMember(){
		return Member.register(createOAuthIdentity("1234"));
	}

	public static Member createMember(OAuthIdentity oAuthIdentity){
		return Member.register(oAuthIdentity);
	}

}
