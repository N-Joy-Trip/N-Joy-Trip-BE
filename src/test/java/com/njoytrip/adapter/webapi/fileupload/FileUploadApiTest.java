package com.njoytrip.adapter.webapi.fileupload;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.BDDMockito.*;

import java.net.URI;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import com.njoytrip.adapter.webapi.fileupload.dto.request.PresignedIssueRequest;
import com.njoytrip.application.fileupload.PresignedIssue;
import com.njoytrip.application.fileupload.PresignedKey;
import com.njoytrip.application.fileupload.Purpose;
import com.njoytrip.application.fileupload.provider.PresignedIssuer;

@ExtendWith(MockitoExtension.class)
class FileUploadApiTest {

	@Mock
	private PresignedIssuer issuer;

	@Test
	void issuePresignedUrl() {
		// given
		PresignedIssueRequest request = new PresignedIssueRequest(Purpose.MEMBER_PROFILE_IMAGE,
			"image/webp", 1024L);
		PresignedKey key = PresignedKey.issue(1L, request.purpose(),
			request.contentType(), request.sizeBytes());
		URI uploadUrl = URI.create("https://example.com/upload");
		given(issuer.issue(1L, request.purpose(), request.contentType(), request.sizeBytes()))
			.willReturn(new PresignedIssue(key, uploadUrl, Map.of()));

		// when
		var response = new FileUploadApi(issuer).issue(1L, request);
		var body = response.getBody();

		// then
		assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
		assertThat(body).isNotNull();
		assertThat(body.objectKey()).isEqualTo(key.objectKey().toString());
		assertThat(body.uploadUrl()).isEqualTo(uploadUrl);
		assertThat(body.headers()).isEmpty();
		then(issuer).should().issue(1L, request.purpose(), request.contentType(), request.sizeBytes());
	}
}
