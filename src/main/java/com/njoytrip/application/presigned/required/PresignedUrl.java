package com.njoytrip.application.presigned.required;

import java.net.URI;
import java.util.Map;

public record PresignedUrl(
	URI uploadUrl,
	Map<String, String> headers
) {
}
