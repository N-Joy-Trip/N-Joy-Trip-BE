package com.njoytrip.adapter.webapi.fileupload.dto.response;

import java.net.URI;
import java.util.Map;

public record PresignedIssueResponse(
	String objectKey,
	URI uploadUrl,
	Map<String, String> headers
) {

}
