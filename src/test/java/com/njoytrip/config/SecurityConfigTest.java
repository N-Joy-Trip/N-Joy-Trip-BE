package com.njoytrip.config;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;

class SecurityConfigTest {

	@Test
	void allowsBothFrontendOrigins() {
		SecurityConfig config = new SecurityConfig();
		ReflectionTestUtils.setField(config, "frontendOrigin", "https://njoytrip.org");
		ReflectionTestUtils.setField(config, "frontendOriginWww", "https://www.njoytrip.org");

		var cors = config.corsConfigurationSource().getCorsConfiguration(new MockHttpServletRequest());

		assertThat(cors).isNotNull();
		assertThat(cors.getAllowedOrigins()).containsExactly("https://njoytrip.org", "https://www.njoytrip.org");
	}
}
