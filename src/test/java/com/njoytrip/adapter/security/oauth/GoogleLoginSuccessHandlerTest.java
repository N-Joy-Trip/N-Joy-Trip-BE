package com.njoytrip.adapter.security.oauth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.njoytrip.application.auth.TokenPair;
import com.njoytrip.application.auth.provider.TokenLifeCycle;
import com.njoytrip.application.member.provider.MemberFinder;
import com.njoytrip.domain.member.Member;
import com.njoytrip.domain.member.OAuthIdentity;
import com.njoytrip.domain.member.enums.MemberStatus;
import com.njoytrip.domain.member.enums.Provider;

@SpringBootTest(classes = GoogleLoginSuccessHandler.class)
class GoogleLoginSuccessHandlerTest {

	@Autowired
	private GoogleLoginSuccessHandler handler;

	@MockitoBean
	private TokenLifeCycle tokenLifeCycle;

	@MockitoBean
	private MemberFinder memberFinder;

	@Value("${auth.redirect-home}")
	private String home;

	@Value("${auth.redirect-onboarding}")
	private String onboarding;

	@Test
	void pendingMember() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest();
		MockHttpServletResponse response = login(request);

		assertThat(response.getRedirectedUrl()).isEqualTo(onboarding);
		assertThat(request.getSession(false).getAttribute(GoogleLoginSuccessHandler.ONBOARDING_SUBJECT))
			.isEqualTo("google-subject");
		assertThat(response.getHeader("Set-Cookie")).isNull();
		then(tokenLifeCycle).should(never()).issue(org.mockito.ArgumentMatchers.anyLong());
	}

	@Test
	void existingPendingMember() throws Exception {
		Member member = member();
		given(member.getStatus()).willReturn(MemberStatus.PENDING);
		MockHttpServletRequest request = new MockHttpServletRequest();
		MockHttpSession session = new MockHttpSession();
		request.setSession(session);

		MockHttpServletResponse response = login(request);

		assertThat(response.getRedirectedUrl()).isEqualTo(onboarding);
		assertThat(session.getAttribute(GoogleLoginSuccessHandler.ONBOARDING_SUBJECT))
			.isEqualTo("google-subject");
		assertThat(session.isInvalid()).isFalse();
		then(tokenLifeCycle).should(never()).issue(org.mockito.ArgumentMatchers.anyLong());
	}

	@Test
	void activeMember() throws Exception {
		Member member = member();
		given(member.isActive()).willReturn(true);
		given(member.getId()).willReturn(1L);
		given(tokenLifeCycle.issue(1L)).willReturn(new TokenPair("access", "refresh"));
		MockHttpServletRequest request = new MockHttpServletRequest();
		MockHttpSession session = new MockHttpSession();
		request.setSession(session);

		assertThat(login(request).getRedirectedUrl()).isEqualTo(home);
		assertThat(session.isInvalid()).isTrue();
	}

	@Test
	void activeMemberWithoutSession() throws Exception {
		Member member = member();
		given(member.isActive()).willReturn(true);
		given(member.getId()).willReturn(1L);
		given(tokenLifeCycle.issue(1L)).willReturn(new TokenPair("access", "refresh"));
		MockHttpServletRequest request = new MockHttpServletRequest();

		MockHttpServletResponse response = login(request);

		assertThat(response.getRedirectedUrl()).isEqualTo(home);
		assertThat(response.getHeaders("Set-Cookie")).hasSize(2);
		assertThat(request.getSession(false)).isNull();
	}

	@Test
	void inactiveMemberCannotLogin() throws Exception {
		member();
		MockHttpServletRequest request = new MockHttpServletRequest();
		MockHttpSession session = new MockHttpSession();
		request.setSession(session);

		MockHttpServletResponse response = login(request);

		assertThat(response.getRedirectedUrl()).isEqualTo(home + "?error=oauth");
		assertThat(session.isInvalid()).isTrue();
		assertThat(response.getHeader("Set-Cookie")).isNull();
		then(tokenLifeCycle).should(never()).issue(org.mockito.ArgumentMatchers.anyLong());
	}

	private Member member() {
		Member member = mock(Member.class);
		given(memberFinder.findByOAuthIdentity(new OAuthIdentity(Provider.GOOGLE, "google-subject")))
			.willReturn(member);
		return member;
	}

	private MockHttpServletResponse login(MockHttpServletRequest request) throws Exception {
		OidcUser oidcUser = mock(OidcUser.class);
		given(oidcUser.getSubject()).willReturn("google-subject");
		Authentication authentication = mock(Authentication.class);
		given(authentication.getPrincipal()).willReturn(oidcUser);
		MockHttpServletResponse response = new MockHttpServletResponse();
		handler.onAuthenticationSuccess(request, response, authentication);
		return response;
	}
}
