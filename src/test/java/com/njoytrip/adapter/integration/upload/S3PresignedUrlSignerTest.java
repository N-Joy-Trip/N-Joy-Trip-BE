package com.njoytrip.adapter.integration.upload;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;

import com.njoytrip.application.fileupload.PresignedKey;
import com.njoytrip.application.fileupload.Purpose;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

@ExtendWith(MockitoExtension.class)
class S3PresignedUrlSignerTest {

	@Mock
	private S3Presigner presigner;

	@Mock
	private PresignedPutObjectRequest signedRequest;

	@InjectMocks
	private S3PresignedUrlSigner signer;

	@BeforeEach
	void setUp() {
		ReflectionTestUtils.setField(signer, "bucket", "njoytrip-test");
	}

	@Test
	void signPut() throws Exception {
		// given
		PresignedKey presignedKey = PresignedKey.issue(1L, Purpose.MEMBER_PROFILE_IMAGE,
			"image/webp", 1024L);
		String contentType = "image/webp";
		URI uploadUrl = URI.create(
			"http://localhost:4566/njoytrip-test/profile.webp?X-Amz-Signature=test"
		);

		given(presigner.presignPutObject(any(PutObjectPresignRequest.class)))
			.willReturn(signedRequest);
		given(signedRequest.url()).willReturn(uploadUrl.toURL());
		given(signedRequest.signedHeaders()).willReturn(Map.of(
			"host", List.of("localhost:4566"),
			"content-type", List.of(contentType)
		));

		// when
		var result = signer.signPut(presignedKey);

		// then
		var captor = ArgumentCaptor.forClass(PutObjectPresignRequest.class);
		then(presigner).should().presignPutObject(captor.capture());

		var request = captor.getValue();
		assertThat(request.signatureDuration()).isEqualTo(Duration.ofMinutes(5));
		assertThat(request.putObjectRequest().bucket()).isEqualTo("njoytrip-test");
		assertThat(request.putObjectRequest().key()).isEqualTo(presignedKey.objectKey().toString());
		assertThat(request.putObjectRequest().contentType()).isEqualTo(contentType);

		assertThat(result.uploadUrl()).isEqualTo(uploadUrl);
		assertThat(result.presignedKey()).isEqualTo(presignedKey);
		assertThat(result.headers())
			.containsExactlyEntriesOf(Map.of("content-type", contentType));
	}
}
