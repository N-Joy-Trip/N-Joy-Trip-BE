package com.njoytrip.adapter.integration.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalTime;

import org.junit.jupiter.api.Test;

import tools.jackson.databind.json.JsonMapper;

class OperatingHoursNormalizerImplTest {

	@Test
	void requestsOnlyOpeningClosingAndNotes() throws Exception {
		var json = JsonMapper.builder().build();
		try (var server = new ChatTestServer(json)) {
			server.completion("""
				{"opensAt":"13:00","closesAt":"21:00","notes":["마지막 주문 20:20","명절 휴무"]}
				""");
			var hours = new OperatingHoursNormalizerImpl(server.client("test-model"), json)
				.normalize("13:00~21:00 (마지막 주문 20:20, 명절 휴무)");
			assertThat(hours.opensAt()).isEqualTo(LocalTime.of(13, 0));
			assertThat(hours.closesAt()).isEqualTo(LocalTime.of(21, 0));
			assertThat(hours.notes()).containsExactly("마지막 주문 20:20", "명절 휴무");
			var request = server.request();
			var schema = request.path("response_format").path("json_schema");
			assertThat(schema.path("strict").asBoolean()).isTrue();
			var required = schema.path("schema").path("required");
			assertThat(required.size()).isEqualTo(3);
			assertThat(required.get(0).asString()).isEqualTo("opensAt");
		}
	}
}
