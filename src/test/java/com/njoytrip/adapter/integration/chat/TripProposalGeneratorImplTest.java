package com.njoytrip.adapter.integration.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.njoytrip.application.chat.ChatContext;
import com.njoytrip.application.chat.ChatIntent;
import com.njoytrip.application.chat.InterpretedQuestion;
import com.njoytrip.application.chat.TripContext;
import com.njoytrip.application.chat.required.TripProposalGenerator.ResolvedMove;

import tools.jackson.databind.json.JsonMapper;

class TripProposalGeneratorImplTest {

	@Test
	void sendsStrictSchemaAndParsesTimeWithoutSendingMemo() throws Exception {
		var jsonMapper = JsonMapper.builder().build();
		try (var server = new ChatTestServer(jsonMapper)) {
			server.completion("""
				{"removedPlaceIds":[],"visits":[{"sourcePlaceId":5,"attractionId":8,"visitDate":"2026-12-22",
				  "startTime":"09:00","endTime":"10:00","visitOrder":1,"reason":"오전 방문","revisit":false}]}
				""");
			var date = LocalDate.of(2026, 12, 22);
			var trip = new TripContext(2, "서울 여행", date, date,
				List.of(new TripContext.Visit(5, 8, "박물관", date, 1, "private-memo")), 0);
			var context = new ChatContext(1, 1, "일정을 바꿔줘", List.of(), null, trip);
			var question = new InterpretedQuestion(ChatIntent.MODIFY_ITINERARY, "박물관", null, null, null, false,
				List.of(), List.of(), false, null);

			var suggestion = new TripProposalGeneratorImpl(server.client("test-model"), jsonMapper)
				.generate(context, question, List.of(), new ResolvedMove(5, date));

			assertThat(suggestion.visits().getFirst().startTime()).isEqualTo(LocalTime.of(9, 0));
			assertThat(suggestion.visits().getFirst().sourcePlaceId()).isEqualTo(5L);
			assertThat(suggestion.removedPlaceIds()).isEmpty();
			var request = server.request();
			var examples = request.path("messages").get(0).path("content").asString();
			assertThat(examples).contains(
				"기존 방문을 유지하고 앞서 추천한 장소 추가",
				"\"sourcePlaceId\":null,\"attractionId\":502",
				"기존 장소를 둘째 날로 이동",
				"\"sourcePlaceId\":22,\"attractionId\":502",
					"운영정보 누락, 휴무, 영업시간 또는 휴게시간 충돌과 관계없이",
					"날짜만 요청하면 두 시각을 null로 둡니다");
			var schema = request.path("response_format").path("json_schema");
			assertThat(schema.path("strict").asBoolean()).isTrue();
			assertThat(schema.path("schema").path("properties").path("visits").path("type").asString()).isEqualTo("array");
			var input = request.path("messages").path(1).path("content").asString();
			assertThat(input).doesNotContain("private-memo");
			var move = jsonMapper.readTree(input).path("move");
			assertThat(move.path("placeId").asLong()).isEqualTo(5L);
			assertThat(move.path("destination").asString()).isEqualTo("2026-12-22");
		}
	}
}
