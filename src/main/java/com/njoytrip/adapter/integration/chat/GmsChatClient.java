package com.njoytrip.adapter.integration.chat;

import java.net.URI;
import java.time.Duration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

final class GmsChatClient {

	private GmsChatClient() {
	}

	static RestClient create(URI endpoint, String model, String key) {
		if (!"https".equalsIgnoreCase(endpoint.getScheme()) || endpoint.getHost() == null
			|| model.isBlank() || key.isBlank()) {
			throw new IllegalArgumentException("GMS 호출용 HTTPS URL, 모델, API 키를 설정하세요.");
		}
		var factory = new SimpleClientHttpRequestFactory();
		factory.setConnectTimeout(Duration.ofSeconds(3));
		factory.setReadTimeout(Duration.ofSeconds(30));
		return RestClient.builder().requestFactory(factory)
			.defaultHeaders(headers -> headers.setBearerAuth(key)).build();
	}
}
