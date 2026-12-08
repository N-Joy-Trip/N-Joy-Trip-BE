package com.njoytrip.application.presigned.provider;

import com.njoytrip.application.presigned.PresignedIssue;
import com.njoytrip.domain.presigned.enums.Purpose;

public interface PresignedIssuer {

	PresignedIssue issue(Long memberId, Purpose purpose, String contentType, Long sizeBytes);

}
