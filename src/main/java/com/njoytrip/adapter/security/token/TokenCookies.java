package com.njoytrip.adapter.security.token;

import java.time.Duration;

import org.springframework.http.ResponseCookie;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class TokenCookies {

	public static final String ACCESS = "accessToken";
	public static final String REFRESH = "refreshToken";

	public static ResponseCookie access(String value, Duration maxAge) {
		return cookie(ACCESS, value, "/", maxAge);
	}

	public static ResponseCookie refresh(String value, Duration maxAge) {
		return cookie(REFRESH, value, "/api/auth", maxAge);
	}


	private static ResponseCookie cookie(String name, String value, String path, Duration maxAge) {
		return ResponseCookie.from(name, value)
			.httpOnly(true)
			.secure(true)
			.sameSite("Strict")
			.path(path)
			.maxAge(maxAge)
			.build();
	}
}
