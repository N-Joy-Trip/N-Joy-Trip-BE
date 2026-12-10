package com.njoytrip.config;

import java.net.URI;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

@Configuration(proxyBeanMethods = false)
public class S3Config {

	@Value("${cloud.aws.s3.region}")
	private String region;

	@Value("${cloud.aws.s3.endpoint:}")
	private String endpoint;

	@Bean(destroyMethod = "close")
	S3Presigner s3Presigner() {
		var builder = S3Presigner.builder()
			.region(Region.of(region));

		if (!endpoint.isBlank()) {
			builder.endpointOverride(URI.create(endpoint))
				.credentialsProvider(StaticCredentialsProvider.create(
					AwsBasicCredentials.create("test", "test")
				))
				.serviceConfiguration(S3Configuration.builder()
					.pathStyleAccessEnabled(true)
					.build());
		}

		return builder.build();
	}
}
