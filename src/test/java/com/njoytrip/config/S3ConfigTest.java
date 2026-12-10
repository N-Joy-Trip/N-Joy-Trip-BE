package com.njoytrip.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;

import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import software.amazon.awssdk.services.s3.model.PutObjectRequest;
import software.amazon.awssdk.services.s3.presigner.model.PutObjectPresignRequest;

class S3ConfigTest {
	private final S3Config config = new S3Config();

	@Test
	void createPresigner() {
		S3Config config = configWithEndpoint("");

		try (var presigner = config.s3Presigner()) {
			assertThat(presigner).isNotNull();
		}
	}

	@Test
	void createLocalStackURL() {
		S3Config config = configWithEndpoint("http://localhost:4566");
		var request = PutObjectPresignRequest.builder()
			.signatureDuration(Duration.ofMinutes(5))
			.putObjectRequest(PutObjectRequest.builder()
				.bucket("njoytrip-local")
				.key("profile.webp")
				.contentType("image/webp")
				.build())
			.build();

		try (var presigner = config.s3Presigner()) {
			var url = presigner.presignPutObject(request).url();

			assertThat(url.getHost()).isEqualTo("localhost");
			assertThat(url.getPort()).isEqualTo(4566);
			assertThat(url.getPath()).isEqualTo("/njoytrip-local/profile.webp");
		}
	}

	private S3Config configWithEndpoint(String endpoint) {
		S3Config config = new S3Config();
		ReflectionTestUtils.setField(config, "region", "ap-northeast-2");
		ReflectionTestUtils.setField(config, "endpoint", endpoint);
		return config;
	}
}