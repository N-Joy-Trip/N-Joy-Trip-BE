package com.njoytrip.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;

@Configuration
public class OpenApiConfig {

	@Bean
	public OpenAPI openAPI() {
		return new OpenAPI().info(new Info()
			.title("N-Joy-Trip API")
			.description("N-Joy-Trip 백엔드 API 명세")
			.version("v1"));
	}
}
