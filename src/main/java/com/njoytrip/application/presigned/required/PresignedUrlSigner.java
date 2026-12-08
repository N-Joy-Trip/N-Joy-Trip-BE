package com.njoytrip.application.presigned.required;

public interface PresignedUrlSigner {
	PresignedUrl signPut(String objectKey, String contentType);
}
