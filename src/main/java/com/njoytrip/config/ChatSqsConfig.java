package com.njoytrip.config;

import java.net.URI;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.sqs.SqsAsyncClient;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = {"chat.enabled", "chat.sqs.enabled"}, havingValue = "true")
public class ChatSqsConfig {

	@Bean(destroyMethod = "close")
	SqsAsyncClient chatSqsClient(@Value("${chat.sqs.region}") String region,
		@Value("${chat.sqs.endpoint}") String endpoint) {
		var builder = SqsAsyncClient.builder().region(Region.of(region));
		if (!endpoint.isBlank()) {
			builder.endpointOverride(URI.create(endpoint))
				.credentialsProvider(StaticCredentialsProvider.create(AwsBasicCredentials.create("test", "test")));
		}
		return builder.build();
	}

	@Bean(defaultCandidate = false)
	ThreadPoolTaskScheduler chatSqsScheduler() {
		var scheduler = new ThreadPoolTaskScheduler();
		scheduler.setThreadNamePrefix("chat-sqs-");
		return scheduler;
	}
}
