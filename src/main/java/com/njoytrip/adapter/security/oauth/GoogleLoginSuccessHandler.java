package com.njoytrip.adapter.security.oauth;

import java.io.IOException;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.stereotype.Component;

import com.njoytrip.application.auth.TokenPair;
import com.njoytrip.application.auth.provider.TokenLifeCycle;
import com.njoytrip.adapter.security.token.TokenCookies;
import com.njoytrip.application.member.provider.MemberFinder;
import com.njoytrip.domain.member.Member;
import com.njoytrip.domain.member.OAuthIdentity;
import com.njoytrip.domain.member.enums.Provider;
import com.njoytrip.domain.member.enums.MemberStatus;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class GoogleLoginSuccessHandler implements AuthenticationSuccessHandler {
	public static final String ONBOARDING_SUBJECT = "googleOnboardingSubject";

	private final TokenLifeCycle tokenLifeCycle;
	private final MemberFinder memberFinder;

	@Value("${auth.redirect-home}")
	private String redirectHome;

	@Value("${auth.redirect-onboarding}")
	private String redirectOnboarding;

	@Value("${auth.token.refresh-ttl}")
	private Duration refreshTtl;

	@Value("${auth.token.access-ttl}")
	private Duration accessTtl;

	@Value("${auth.onboarding-session-ttl}")
	private Duration onboardingSessionTtl;

	@Override
	public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
		Authentication authentication) throws IOException, ServletException {

		OidcUser oidcUser = (OidcUser)authentication.getPrincipal();
		OAuthIdentity oAuthIdentity = new OAuthIdentity(Provider.GOOGLE, oidcUser.getSubject());

		Member member = memberFinder.findByOAuthIdentity(oAuthIdentity);
		HttpSession session = request.getSession(false);
		SecurityContextHolder.clearContext();
		if (member == null || member.getStatus() == MemberStatus.PENDING) {
			if (session == null) {
				session = request.getSession();
			}
			session.removeAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
			session.setAttribute(ONBOARDING_SUBJECT, oidcUser.getSubject());
			session.setMaxInactiveInterval((int) onboardingSessionTtl.toSeconds());
			response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
			response.sendRedirect(redirectOnboarding);
			return;
		}
		if (session != null) {
			session.invalidate();
		}

		if (!member.isActive()) {
			response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
			response.sendRedirect(redirectHome + "?error=oauth");
			return;
		}

		TokenPair tokenPair = tokenLifeCycle.issue(member.getId());
		response.addHeader(HttpHeaders.SET_COOKIE,
			TokenCookies.access(tokenPair.accessToken(), accessTtl).toString());
		response.addHeader(HttpHeaders.SET_COOKIE,
			TokenCookies.refresh(tokenPair.refreshToken(), refreshTtl).toString());
		response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");

		response.sendRedirect(redirectHome);
	}
}
