package com.njoytrip.adapter.security;

import org.springframework.http.HttpMethod;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.stereotype.Component;

import jakarta.servlet.http.HttpServletRequest;

@Component
public class PublicApiRequestMatcher implements RequestMatcher {

	@Override
	public boolean matches(HttpServletRequest request) {
		String path = request.getRequestURI().substring(request.getContextPath().length());
		if (HttpMethod.GET.matches(request.getMethod())) {
			return path.equals("/api/auth/csrf")
				|| path.equals("/api/attractions")
				|| path.startsWith("/api/attractions/");
		}
		if (HttpMethod.POST.matches(request.getMethod())) {
			return path.equals("/api/auth/reissue")
				|| path.equals("/api/auth/logout")
				|| path.equals("/api/members/onboarding");
		}
		return false;
	}
}
