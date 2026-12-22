package com.njoytrip.application.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

import java.util.List;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

import com.njoytrip.application.chat.ChatContext.ConversationTurn;
import com.njoytrip.application.chat.required.ChatSummarizer;
import com.njoytrip.application.chat.required.ChatSummaryRepository;
import com.njoytrip.domain.chat.ChatMessage;
import com.njoytrip.domain.chat.ChatRoom;
import com.njoytrip.domain.chat.ChatSummary;
import com.njoytrip.domain.chat.enums.ChatMessageStatus;
import com.njoytrip.domain.trip.Trip;

import jakarta.persistence.EntityManager;

@SpringBootTest(properties = "chat.summary.enabled=true")
@Transactional
class ChatSummaryServiceTest {

	@Autowired ChatSummaryService service;
	@Autowired ChatSummaryRepository summaries;
	@Autowired ChatContextService contexts;
	@Autowired EntityManager em;
	@MockitoBean ChatSummarizer summarizer;

	@Test
	void summarizesInBatchesAndKeepsEveryTurnAfterCheckpoint() {
		var room = room();
		var otherRoom = room();
		var other = completed(otherRoom, 99);
		for (int i = 1; i <= 9; i++) {
			finished(completed(room, i));
		}
		assertThat(summaries.findById(room.getId())).isEmpty();
		var tenth = completed(room, 10);
		given(summarizer.summarize(eq(null), anyList())).willReturn("장거리 도보 제외");
		finished(tenth);
		finished(tenth);
		finished(other);
		assertThat(summaries.findById(otherRoom.getId())).isEmpty();

		for (int i = 11; i <= 12; i++) {
			finished(completed(room, i));
		}
		var next = message(room, 13);
		var context = contexts.findContext(next.getId());
		assertThat(context.summary()).isEqualTo("장거리 도보 제외");
		assertThat(context.history()).extracting(ConversationTurn::question)
			.containsExactly("질문6", "질문7", "질문8", "질문9", "질문10", "질문11", "질문12");
		assertThat(em.createQuery("select count(m) from ChatMessage m where m.room.id = :id", Long.class)
			.setParameter("id", room.getId()).getSingleResult()).isEqualTo(13);

		given(summarizer.summarize(eq("장거리 도보 제외"), anyList())).willReturn("짧은 도보 가능");
		complete(next);
		finished(next);
		finished(completed(room, 14));
		finished(completed(room, 15));
		var updated = contexts.findContext(message(room, 16).getId());
		assertThat(updated.summary()).isEqualTo("짧은 도보 가능");
		assertThat(updated.history()).extracting(ConversationTurn::question)
			.containsExactly("질문11", "질문12", "질문13", "질문14", "질문15");
		verify(summarizer).summarize(null, turns(1));
		verify(summarizer).summarize("장거리 도보 제외", turns(6));
		verifyNoMoreInteractions(summarizer);
	}

	@Test
	void retriesFailedSummaryOnNextCompletionWithoutLosingHistory() {
		var room = room();
		given(summarizer.summarize(eq(null), anyList()))
			.willThrow(new IllegalStateException("GMS unavailable")).willReturn("부모님 동행");
		for (int i = 1; i <= 10; i++) {
			finished(completed(room, i));
		}
		var next = message(room, 11);
		assertThat(summaries.findById(room.getId())).isEmpty();
		assertThat(contexts.findContext(next.getId()).history()).hasSize(10);
		complete(next);
		finished(next);
		assertThat(summaries.findById(room.getId()).orElseThrow().getSummary()).isEqualTo("부모님 동행");
	}

	@Test
	void retainsHistoryUntilAValidFiveThousandCharacterSummaryIsAvailable() {
		var room = room();
		String limit = "가".repeat(ChatSummary.MAX_LENGTH);
		given(summarizer.summarize(eq(null), anyList())).willReturn(limit + "나", limit);
		for (int i = 1; i <= 10; i++) {
			finished(completed(room, i));
		}
		assertThat(summaries.findById(room.getId())).isEmpty();

		finished(completed(room, 11));

		var context = contexts.findContext(message(room, 12).getId());
		assertThat(context.summary()).isEqualTo(limit);
		assertThat(context.history()).hasSize(6);
	}

	@Test
	void waitsForOlderUnfinishedTurnBeforeAdvancingCheckpoint() {
		var room = room();
		var first = message(room, 1);
		for (int i = 2; i <= 11; i++) {
			finished(completed(room, i));
		}
		assertThat(summaries.findById(room.getId())).isEmpty();
		complete(first);
		given(summarizer.summarize(null, turns(1))).willReturn("누적 요약");
		finished(completed(room, 12));
		verify(summarizer).summarize(null, turns(1));
	}

	private List<ConversationTurn> turns(int first) {
		return IntStream.range(first, first + 5)
			.mapToObj(i -> new ConversationTurn("질문" + i, "답변")).toList();
	}

	private ChatRoom room() {
		var trip = Trip.create(7L, "속초 여행", null, null);
		em.persist(trip);
		var room = ChatRoom.create(trip);
		em.persist(room);
		return room;
	}

	private ChatMessage message(ChatRoom room, int index) {
		var message = ChatMessage.create(em.getReference(ChatRoom.class, room.getId()), "질문" + index);
		em.persist(message);
		return message;
	}

	private ChatMessage completed(ChatRoom room, int index) {
		var message = message(room, index);
		complete(message);
		return message;
	}

	private void complete(ChatMessage message) {
		em.createQuery("update ChatMessage m set m.status = COMPLETED, m.answer = '답변' where m.id = :id")
			.setParameter("id", message.getId()).executeUpdate();
		em.clear();
	}

	private void finished(ChatMessage message) {
		service.onFinished(new ChatMessageFinished(message.getId(), ChatMessageStatus.COMPLETED, "답변"));
		em.flush();
	}
}
