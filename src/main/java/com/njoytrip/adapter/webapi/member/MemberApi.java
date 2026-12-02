package com.njoytrip.adapter.webapi.member;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.njoytrip.adapter.webapi.member.dto.MemberMapper;
import com.njoytrip.adapter.webapi.member.dto.request.MemberInfoUpdateRequest;
import com.njoytrip.adapter.webapi.member.dto.request.MemberOnboardingRequest;
import com.njoytrip.adapter.webapi.member.dto.response.MemberInfoResponse;
import com.njoytrip.application.member.provider.MemberFinder;
import com.njoytrip.application.member.provider.MemberLifeCycle;
import com.njoytrip.application.member.provider.MemberUpdater;
import com.njoytrip.domain.member.Member;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/members")
public class MemberApi {

	private final MemberLifeCycle memberLifeCycle;
	private final MemberFinder memberFinder;
	private final MemberUpdater memberUpdater;

	@PatchMapping("/me/onboarding")
	public ResponseEntity<MemberInfoResponse> onboard(
		/*@AuthenticationPrincipal */ Long memberId,
		@Valid @RequestBody MemberOnboardingRequest request
	) {
		Member member = memberLifeCycle.onboard(memberId, request);

		return ResponseEntity.status(HttpStatus.OK).body(MemberMapper.toInfoResponse(member));
	}

	@GetMapping("/me")
	public ResponseEntity<MemberInfoResponse> findMe(
		/*@AuthenticationPrincipal*/ Long memberId
	) {
		Member member = memberFinder.findById(memberId);

		return ResponseEntity.status(HttpStatus.OK).body(MemberMapper.toInfoResponse(member));
	}

	@DeleteMapping("/me")
	public ResponseEntity<Void> deactivate(
		/*@AuthenticationPrincipal*/ Long memberId
	) {
		memberLifeCycle.deactivate(memberId);

		return ResponseEntity.noContent().build();
	}

	@PatchMapping("/me")
	public ResponseEntity<MemberInfoResponse> updateInfo(
		/*@AuthenticationPrincipal*/ Long memberId,
		@Valid @RequestBody MemberInfoUpdateRequest request
	) {
		Member member = memberUpdater.updateInfo(memberId, request);

		return ResponseEntity.ok(MemberMapper.toInfoResponse(member));
	}
}
