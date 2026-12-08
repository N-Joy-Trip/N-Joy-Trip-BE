package com.njoytrip.adapter.webapi.presigned;

import com.njoytrip.adapter.webapi.presigned.dto.PresignedMapper;
import com.njoytrip.adapter.webapi.presigned.dto.request.PresignedIssueRequest;
import com.njoytrip.adapter.webapi.presigned.dto.response.PresignedIssueResponse;
import com.njoytrip.application.presigned.provider.PresignedIssuer;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/members/{memberId}/presigned-keys")
public class PresignedApi {

	private final PresignedIssuer presignedIssuer;

	@PostMapping
	public PresignedIssueResponse issue(
		@PathVariable Long memberId,
		@Valid @RequestBody PresignedIssueRequest request
	) {
		return PresignedMapper.toIssueResponse(presignedIssuer.issue(
			memberId, request.purpose(), request.contentType(), request.sizeBytes()
		));
	}
}
