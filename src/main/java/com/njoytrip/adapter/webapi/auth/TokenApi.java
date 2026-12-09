package com.njoytrip.adapter.webapi.auth;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.njoytrip.application.auth.TokenPair;
import com.njoytrip.application.auth.provider.TokenLifeCycle;

import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/auth")
public class TokenApi {
	private final TokenLifeCycle tokenLifeCycle;

	@Value("${auth.token.refresh-ttl}")
	private Duration refreshTtl;

	@PostMapping("/tokens")
	public ResponseEntity<Void> issue(
		@RequestAttribute(name = "authenticatedMemberId", required = false)
		Long memberId
	) {
		if (memberId == null) {
			return ResponseEntity.status(HttpStatus.UNAUTHORIZED).build();
		}

		TokenPair tokens = tokenLifeCycle.issue(memberId);

		ResponseCookie cookie = ResponseCookie.from("refreshToken", tokens.refreshToken())
			.httpOnly(true)
			.secure(true)
			.sameSite("Lax")
			.path("/api/auth")
			.maxAge(refreshTtl)
			.build();

		return ResponseEntity.ok()
			.header(HttpHeaders.AUTHORIZATION, "Bearer " + tokens.accessToken())
			.header(HttpHeaders.SET_COOKIE, cookie.toString())
			.cacheControl(CacheControl.noStore())
			.build();
	}
}
