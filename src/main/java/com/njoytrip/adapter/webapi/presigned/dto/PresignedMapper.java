package com.njoytrip.adapter.webapi.presigned.dto;

import com.njoytrip.adapter.webapi.presigned.dto.response.PresignedIssueResponse;
import com.njoytrip.application.presigned.PresignedIssue;

public class PresignedMapper {
	public static PresignedIssueResponse toIssueResponse(PresignedIssue presignedIssue) {
		return new PresignedIssueResponse(
			presignedIssue.presignedKey().objectKey().toString(),
			presignedIssue.presignedUrl().uploadUrl(),
			presignedIssue.presignedUrl().headers()
		);
	}
}
