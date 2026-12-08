package com.njoytrip.adapter.integration;

import java.net.URI;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import com.njoytrip.application.presigned.required.PresignedUrlSigner;
import com.njoytrip.application.presigned.required.PresignedUrl;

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
	public PresignedUrl signPut(String objectKey, String contentType) {
		PutObjectRequest putRequest = PutObjectRequest.builder()
			.bucket(bucket)
			.key(objectKey)
			.contentType(contentType)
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

		return new PresignedUrl(
			URI.create(signed.url().toExternalForm()),
			Map.copyOf(headers)
		);
	}
}
