package com.njoytrip.application.fileupload;

import java.net.URI;
import java.util.Map;

public record PresignedIssue(
	PresignedKey presignedKey,
	URI uploadUrl,
	Map<String, String> headers
) {
}
