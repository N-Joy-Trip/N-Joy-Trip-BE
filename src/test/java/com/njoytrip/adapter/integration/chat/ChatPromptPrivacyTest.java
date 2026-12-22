package com.njoytrip.adapter.integration.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.njoytrip.application.chat.ChatContext;
import com.njoytrip.application.chat.ChatContext.ConversationTurn;
import com.njoytrip.application.chat.TripContext;

class ChatPromptPrivacyTest {

	@Test
	void masksPersonalValuesWithoutChangingTravelDatesOrAttractionNames() {
		var date = LocalDate.parse("2027-03-12");
		var visit = new TripContext.Visit(1, 2, "물빛공원", date, 1);
		var original = new ChatContext(1, 2,
			"010-0000-0000, test@example.invalid, 900101-1234567, 예약번호: TEST123456",
			List.of(new ConversationTurn("이름: 홍길동", "+82 10 0000 0000")),
			"성명: 김철수", new TripContext(5, "test@example.invalid 여행", date, date, List.of(visit)));

		var masked = ChatPromptPrivacy.context(original);

		assertThat(masked.question()).contains("[전화번호 가림]", "[이메일 가림]", "[주민등록번호 가림]", "예약번호 [가림]");
		assertThat(masked.history()).containsExactly(new ConversationTurn("이름: [가림]", "[전화번호 가림]"));
		assertThat(masked.summary()).isEqualTo("성명: [가림]");
		assertThat(masked.trip().title()).isEqualTo("[이메일 가림] 여행");
		assertThat(masked.trip().startDate()).isEqualTo(date);
		assertThat(masked.trip().visits()).containsExactly(visit);
		assertThat(ChatPromptPrivacy.redact("2027-03-12 10:00, 경주시 불국로 163")).isEqualTo("2027-03-12 10:00, 경주시 불국로 163");
	}
}
