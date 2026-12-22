package com.njoytrip.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "chat.enabled", havingValue = "true")
public class ChatWorkerConfig {

	@Bean(defaultCandidate = false)
	ThreadPoolTaskScheduler chatScheduler() {
		var scheduler = new ThreadPoolTaskScheduler();
		scheduler.setPoolSize(1);
		scheduler.setThreadNamePrefix("chat-dispatch-");
		return scheduler;
	}

	@Bean(defaultCandidate = false)
	ThreadPoolTaskExecutor chatAnswerExecutor(@Value("${chat.worker-concurrency:8}") int concurrency) {
		var executor = new ThreadPoolTaskExecutor();
		executor.setCorePoolSize(concurrency);
		executor.setMaxPoolSize(concurrency);
		executor.setQueueCapacity(concurrency);
		executor.setThreadNamePrefix("chat-answer-");
		executor.setWaitForTasksToCompleteOnShutdown(true);
		executor.setAwaitTerminationSeconds(30);
		return executor;
	}
}
