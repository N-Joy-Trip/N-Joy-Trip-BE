package com.njoytrip.application.presigned;

import com.njoytrip.application.presigned.required.PresignedUrl;
import com.njoytrip.domain.presigned.PresignedKey;

public record PresignedIssue(
	PresignedKey presignedKey,
	PresignedUrl presignedUrl
) {
}
