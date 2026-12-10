package com.njoytrip.adapter.security.token;

import java.io.IOException;
import java.time.Duration;
import java.util.Arrays;

import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.logout.LogoutSuccessHandler;
import org.springframework.stereotype.Component;

import com.njoytrip.adapter.security.SecurityErrorHandler;
import com.njoytrip.application.auth.provider.TokenLifeCycle;
import com.njoytrip.application.common.BusinessException;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Component
@RequiredArgsConstructor
public class TokenLogoutHandler implements LogoutSuccessHandler {

	private final TokenLifeCycle tokenLifeCycle;
	private final SecurityErrorHandler securityErrorHandler;

	@Override
	public void onLogoutSuccess(HttpServletRequest request, HttpServletResponse response,
		Authentication authentication) throws IOException, ServletException {
		try {
			tokenLifeCycle.logout(accessToken(request), refreshToken(request));
		} catch (BusinessException exception) {
			securityErrorHandler.commence(request, response, new BadCredentialsException("Invalid logout token"));
			return;
		} catch (RuntimeException exception) {
			response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
			return;
		}

		response.addHeader(HttpHeaders.SET_COOKIE, TokenCookies.access("", Duration.ZERO).toString());
		response.addHeader(HttpHeaders.SET_COOKIE, TokenCookies.refresh("", Duration.ZERO).toString());
		response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
		response.setStatus(HttpServletResponse.SC_NO_CONTENT);
	}

	private String accessToken(HttpServletRequest request) {
		return cookie(request, TokenCookies.ACCESS);
	}

	private String refreshToken(HttpServletRequest request) {
		return cookie(request, TokenCookies.REFRESH);
	}

	private String cookie(HttpServletRequest request, String name) {
		Cookie[] cookies = request.getCookies();
		if (cookies == null) {
			return null;
		}
		return Arrays.stream(cookies)
			.filter(cookie -> name.equals(cookie.getName()))
			.map(Cookie::getValue)
			.findFirst()
			.orElse(null);
	}
}
