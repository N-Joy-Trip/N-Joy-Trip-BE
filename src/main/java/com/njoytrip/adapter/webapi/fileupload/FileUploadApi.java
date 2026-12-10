package com.njoytrip.adapter.webapi.fileupload;

import com.njoytrip.adapter.webapi.fileupload.dto.request.PresignedIssueRequest;
import com.njoytrip.adapter.webapi.fileupload.dto.response.PresignedIssueResponse;
import com.njoytrip.application.fileupload.PresignedIssue;
import com.njoytrip.application.fileupload.provider.PresignedIssuer;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/members/{memberId}/presigned-keys")
public class FileUploadApi {

	private final PresignedIssuer presignedIssuer;

	@PostMapping
	public ResponseEntity<PresignedIssueResponse> issue(
		@PathVariable Long memberId,
		@Valid @RequestBody PresignedIssueRequest request
	) {
		PresignedIssue issued = presignedIssuer.issue(
			memberId, request.purpose(), request.contentType(), request.sizeBytes());
		return ResponseEntity.ok(new PresignedIssueResponse(
			issued.presignedKey().objectKey().toString(),
			issued.uploadUrl(), issued.headers()));
	}
}
