package com.njoytrip.adapter.webapi.chat;

import java.io.IOException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.njoytrip.application.chat.ChatMessageFinished;
import com.njoytrip.application.chat.ChatMessageProgress;
import com.njoytrip.application.chat.provider.ChatFinder;
import com.njoytrip.domain.chat.ChatMessage;
import com.njoytrip.domain.chat.enums.ChatMessageStatus;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class ChatMessageStream {

	private final ChatFinder chatFinder;
	private final Map<Long, Set<SseEmitter>> listeners = new HashMap<>();

	public SseEmitter subscribe(long memberId, long planId, long messageId) {
		ChatMessage message = chatFinder.findMessage(memberId, planId, messageId);
		var emitter = new SseEmitter(25_000L);
		if (finished(message)) {
			sendAnswer(emitter, result(message));
			return emitter;
		}

		emitter.onCompletion(() -> remove(messageId, emitter));
		emitter.onError(error -> remove(messageId, emitter));
		emitter.onTimeout(() -> {
			remove(messageId, emitter);
			emitter.complete();
		});
		synchronized (listeners) {
			listeners.computeIfAbsent(messageId, id -> new HashSet<>()).add(emitter);
		}

		try {
			// Check again in case the worker finished before registration.
			message = chatFinder.findMessage(memberId, planId, messageId);
			if (finished(message) && remove(messageId, emitter)) {
				sendAnswer(emitter, result(message));
			}
		} catch (RuntimeException exception) {
			remove(messageId, emitter);
			throw exception;
		}
		return emitter;
	}

	@EventListener
	void onProgress(ChatMessageProgress progress) {
		Set<SseEmitter> subscribers;
		synchronized (listeners) {
			subscribers = Set.copyOf(listeners.getOrDefault(progress.messageId(), Set.of()));
		}
		for (SseEmitter emitter : subscribers) {
			try {
				emitter.send(SseEmitter.event().name("partial").data(progress, MediaType.APPLICATION_JSON));
			} catch (IOException | IllegalStateException exception) {
				remove(progress.messageId(), emitter);
			}
		}
	}

	@EventListener
	@Order(0)
	void onFinished(ChatMessageFinished result) {
		Set<SseEmitter> subscribers;
		synchronized (listeners) {
			subscribers = listeners.remove(result.messageId());
		}
		if (subscribers != null) {
			subscribers.forEach(emitter -> sendAnswer(emitter, result));
		}
	}

	private boolean remove(long messageId, SseEmitter emitter) {
		synchronized (listeners) {
			var subscribers = listeners.get(messageId);
			if (subscribers == null) {
				return false;
			}
			boolean removed = subscribers.remove(emitter);
			if (subscribers.isEmpty()) {
				listeners.remove(messageId);
			}
			return removed;
		}
	}

	private void sendAnswer(SseEmitter emitter, ChatMessageFinished result) {
		try {
			emitter.send(SseEmitter.event().name("answer").data(result, MediaType.APPLICATION_JSON));
			emitter.complete();
		} catch (IOException | IllegalStateException exception) {
			// A closed connection can recover the result from the database.
		}
	}

	private boolean finished(ChatMessage message) {
		return message.getStatus() == ChatMessageStatus.COMPLETED || message.getStatus() == ChatMessageStatus.FAILED;
	}

	private ChatMessageFinished result(ChatMessage message) {
		return new ChatMessageFinished(message.getId(), message.getStatus(), message.getAnswer(), message.getProposalId(),
			message.getRecommendations());
	}
}
