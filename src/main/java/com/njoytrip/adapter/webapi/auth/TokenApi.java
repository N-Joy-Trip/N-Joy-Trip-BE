package com.njoytrip.adapter.webapi.auth;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.njoytrip.application.auth.TokenPair;
import com.njoytrip.application.auth.provider.TokenLifeCycle;
import com.njoytrip.adapter.security.token.TokenCookies;

import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/auth")
public class TokenApi {
	private final TokenLifeCycle tokenLifeCycle;

	@Value("${auth.token.refresh-ttl}")
	private Duration refreshTtl;

	@Value("${auth.token.access-ttl}")
	private Duration accessTtl;

	@PostMapping("/reissue")
	public ResponseEntity<Void> reissue(
		@CookieValue(value = TokenCookies.ACCESS, required = false) String accessToken,
		@CookieValue(value = TokenCookies.REFRESH) @NotBlank String refreshToken
	) {
		TokenPair tokens = tokenLifeCycle.reissue(accessToken, refreshToken);

		return ResponseEntity.ok()
			.header(HttpHeaders.SET_COOKIE, TokenCookies.access(tokens.accessToken(), accessTtl).toString())
			.header(HttpHeaders.SET_COOKIE, TokenCookies.refresh(tokens.refreshToken(), refreshTtl).toString())
			.cacheControl(CacheControl.noStore())
			.build();
	}

	@GetMapping("/csrf")
	public ResponseEntity<CsrfToken> csrf(CsrfToken csrfToken) {
		return ResponseEntity.ok(csrfToken);
	}
}
