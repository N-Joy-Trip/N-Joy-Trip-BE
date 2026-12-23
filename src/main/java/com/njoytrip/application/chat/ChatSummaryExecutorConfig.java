package com.njoytrip.application.chat;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "chat.summary.enabled", havingValue = "true")
class ChatSummaryExecutorConfig {

	@Bean(defaultCandidate = false)
	ThreadPoolTaskExecutor chatSummaryExecutor() {
		var executor = new ThreadPoolTaskExecutor();
		executor.setCorePoolSize(1);
		executor.setMaxPoolSize(1);
		executor.setQueueCapacity(64);
		executor.setThreadNamePrefix("chat-summary-");
		return executor;
	}
}
