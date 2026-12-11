package com.njoytrip.adapter.webapi.member;

import org.springframework.http.HttpStatus;
import org.springframework.http.HttpHeaders;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.beans.factory.annotation.Value;
import java.time.Duration;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.njoytrip.adapter.webapi.member.dto.MemberMapper;
import com.njoytrip.adapter.webapi.member.dto.request.MemberInfoUpdateRequest;
import com.njoytrip.adapter.webapi.member.dto.request.MemberOnboardingRequest;
import com.njoytrip.adapter.webapi.member.dto.response.MemberInfoResponse;
import com.njoytrip.application.member.provider.MemberFinder;
import com.njoytrip.application.member.provider.MemberUpdater;
import com.njoytrip.application.auth.TokenPair;
import com.njoytrip.application.auth.provider.TokenLifeCycle;
import com.njoytrip.application.auth.TokenErrorCode;
import com.njoytrip.application.common.BusinessException;
import com.njoytrip.adapter.security.oauth.GoogleLoginSuccessHandler;
import com.njoytrip.adapter.security.token.TokenCookies;
import com.njoytrip.domain.member.Member;

import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/members")
public class MemberApi {

	private final TokenLifeCycle tokenLifeCycle;
	private final MemberFinder memberFinder;
	private final MemberUpdater memberUpdater;

	@Value("${auth.token.access-ttl}")
	private Duration accessTtl;

	@Value("${auth.token.refresh-ttl}")
	private Duration refreshTtl;

	@PostMapping("/onboarding")
	public ResponseEntity<MemberInfoResponse> onboard(
		HttpServletRequest servletRequest,
		@Valid @RequestBody MemberOnboardingRequest request
	) {
		HttpSession session = servletRequest.getSession(false);
		if (session == null || session.getAttribute(GoogleLoginSuccessHandler.ONBOARDING_SUBJECT) == null) {
			throw new BusinessException(TokenErrorCode.TOKEN_UNAUTHORIZED);
		}
		String providerId = (String) session.getAttribute(GoogleLoginSuccessHandler.ONBOARDING_SUBJECT);
		TokenPair tokenPair = tokenLifeCycle.completeOnboarding(providerId, request.nickname());
		session.invalidate();
		return ResponseEntity.noContent()
			.header(HttpHeaders.SET_COOKIE, TokenCookies.access(tokenPair.accessToken(), accessTtl).toString())
			.header(HttpHeaders.SET_COOKIE, TokenCookies.refresh(tokenPair.refreshToken(), refreshTtl).toString())
			.cacheControl(CacheControl.noStore())
			.build();
	}

	@GetMapping("/me")
	public ResponseEntity<MemberInfoResponse> findMe(
		@AuthenticationPrincipal Long memberId
	) {
		Member member = memberFinder.findById(memberId);

		return ResponseEntity.status(HttpStatus.OK).body(MemberMapper.toInfoResponse(member));
	}

	@PatchMapping("/me")
	public ResponseEntity<Void> updateInfo(
		@AuthenticationPrincipal Long memberId,
		@Valid @RequestBody MemberInfoUpdateRequest request
	) {
		memberUpdater.updateInfo(memberId, request.nickname(), request.imageUrl());

		return ResponseEntity.noContent().build();
	}
}
