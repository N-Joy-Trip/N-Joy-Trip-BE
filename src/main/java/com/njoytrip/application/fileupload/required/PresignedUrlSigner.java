package com.njoytrip.application.fileupload.required;

import com.njoytrip.application.fileupload.PresignedIssue;
import com.njoytrip.application.fileupload.PresignedKey;

public interface PresignedUrlSigner {
	PresignedIssue signPut(PresignedKey presignedKey);
}
