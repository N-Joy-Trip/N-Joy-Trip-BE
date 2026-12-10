package com.njoytrip.application.fileupload.provider;

import com.njoytrip.application.fileupload.PresignedIssue;
import com.njoytrip.application.fileupload.Purpose;

public interface PresignedIssuer {

	PresignedIssue issue(Long memberId, Purpose purpose, String contentType, Long sizeBytes);

}
