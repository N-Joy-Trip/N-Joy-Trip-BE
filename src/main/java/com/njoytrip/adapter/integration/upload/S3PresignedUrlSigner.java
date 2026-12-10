package com.njoytrip.adapter.integration.upload;

import java.net.URI;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.njoytrip.application.fileupload.required.PresignedUrlSigner;
import com.njoytrip.application.fileupload.PresignedIssue;
import com.njoytrip.application.fileupload.PresignedKey;

import lombok.RequiredArgsConstructor;
import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.PresignedPutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

@Component
@RequiredArgsConstructor
public class S3PresignedUrlSigner implements PresignedUrlSigner {

	private static final Duration URL_TTL = Duration.ofMinutes(5);

	private final S3Presigner presigner;

	@Value("${cloud.aws.s3.bucket}")
	private String bucket;

	@Override
	public PresignedIssue signPut(PresignedKey presignedKey) {
		PutObjectRequest putRequest = PutObjectRequest.builder()
			.bucket(bucket)
			.key(presignedKey.objectKey().toString())
			.contentType(presignedKey.contentType())
			.build();

		PresignedPutObjectRequest signed = presigner.presignPutObject(
			PutObjectPresignRequest.builder()
				.signatureDuration(URL_TTL)
				.putObjectRequest(putRequest)
				.build()
		);

		Map<String, String> headers = new HashMap<>();
		signed.signedHeaders().forEach((name, values) -> {
			if (!"host".equalsIgnoreCase(name)) {
				headers.put(name, String.join(", ", values));
			}
		});

		return new PresignedIssue(
			presignedKey,
			URI.create(signed.url().toExternalForm()),
			Map.copyOf(headers)
		);
	}
}
