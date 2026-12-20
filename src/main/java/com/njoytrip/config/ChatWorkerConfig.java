package com.njoytrip.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "chat.enabled", havingValue = "true")
public class ChatWorkerConfig {

	@Bean(defaultCandidate = false)
	ThreadPoolTaskScheduler chatScheduler() {
		var scheduler = new ThreadPoolTaskScheduler();
		scheduler.setThreadNamePrefix("chat-worker-");
		return scheduler;
	}
}
