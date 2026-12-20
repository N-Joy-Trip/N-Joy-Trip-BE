package com.njoytrip.adapter.security.token;

import java.io.IOException;
import java.util.List;

import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;
import org.springframework.security.web.context.RequestAttributeSecurityContextRepository;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import com.njoytrip.adapter.security.SecurityErrorHandler;
import com.njoytrip.adapter.security.PublicApiRequestMatcher;
import com.njoytrip.application.auth.provider.TokenFinder;
import com.njoytrip.application.common.BusinessException;
import com.njoytrip.application.member.provider.MemberFinder;
import com.njoytrip.domain.member.Member;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

	private final TokenFinder tokenFinder;
	private final MemberFinder memberFinder;
	private final SecurityErrorHandler securityErrorHandler;
	private final PublicApiRequestMatcher publicApiRequestMatcher;
	private final RequestAttributeSecurityContextRepository requestContext = new RequestAttributeSecurityContextRepository();

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		String path = request.getRequestURI().substring(request.getContextPath().length());
		return !path.startsWith("/api/")
			|| publicApiRequestMatcher.matches(request);
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
		FilterChain filterChain) throws ServletException, IOException {
		// 토큰을 검증하고 현재 회원의 권한을 요청에 설정한다.
		String token = accessToken(request);
		if (token == null || token.isBlank()) {
			reject(request, response);
			return;
		}
		try {
			Long memberId = tokenFinder.verifyAccessToken(token).memberId();
			Member member = memberFinder.findById(memberId);
			if (!member.isActive()) {
				reject(request, response);
				return;
			}

			Authentication authentication = new PreAuthenticatedAuthenticationToken(
				memberId, null, List.of(new SimpleGrantedAuthority("ROLE_" + member.getRole().name())));
			SecurityContext context = SecurityContextHolder.createEmptyContext();
			context.setAuthentication(authentication);
			SecurityContextHolder.setContext(context);
			requestContext.saveContext(context, request, response);

		} catch (BusinessException exception) {
			reject(request, response);
			return;
		}

		filterChain.doFilter(request, response);
	}

	private String accessToken(HttpServletRequest request) {
		Cookie[] cookies = request.getCookies();
		if (cookies == null) {
			return null;
		}
		for (Cookie cookie : cookies) {
			if (TokenCookies.ACCESS.equals(cookie.getName())) {
				return cookie.getValue();
			}
		}
		return null;
	}

	private void reject(HttpServletRequest request, HttpServletResponse response)
		throws ServletException, IOException {
		// 인증 정보를 지운 뒤 공통 401 응답을 보낸다.
		SecurityContextHolder.clearContext();
		securityErrorHandler.commence(request, response, new BadCredentialsException("Invalid access token"));
	}
}
