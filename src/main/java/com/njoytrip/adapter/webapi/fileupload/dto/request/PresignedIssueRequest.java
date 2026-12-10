package com.njoytrip.adapter.webapi.fileupload.dto.request;

import com.njoytrip.application.fileupload.Purpose;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record PresignedIssueRequest(
	@NotNull Purpose purpose,
	@NotBlank String contentType,
	@NotNull @Positive @Max(2L * 1024 * 1024) Long sizeBytes
) {

}
