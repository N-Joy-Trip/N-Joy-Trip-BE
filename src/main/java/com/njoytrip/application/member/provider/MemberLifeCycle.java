package com.njoytrip.application.member.provider;

import com.njoytrip.domain.member.Member;
import com.njoytrip.domain.member.OAuthIdentity;

public interface MemberLifeCycle {

	Member register(OAuthIdentity oAuthIdentity, String nickname);

}
