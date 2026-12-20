package com.njoytrip.adapter.webapi.chat;

import java.net.URI;

import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.njoytrip.adapter.webapi.chat.dto.ChatMapper;
import com.njoytrip.adapter.webapi.chat.dto.request.SendMessageRequest;
import com.njoytrip.adapter.webapi.chat.dto.response.MessageResponse;
import com.njoytrip.adapter.webapi.common.dto.CursorResponse;
import com.njoytrip.application.chat.provider.ChatFinder;
import com.njoytrip.application.chat.provider.ChatSender;
import com.njoytrip.domain.chat.ChatMessage;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Positive;
import lombok.RequiredArgsConstructor;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/trips/plans/{planId}/chat/messages")
public class ChatApi {

	private final ChatSender chatSender;
	private final ChatFinder chatFinder;
	private final ChatMessageStream chatMessageStream;

	@PostMapping
	public ResponseEntity<MessageResponse> send(@AuthenticationPrincipal Long memberId, @PathVariable long planId,
		@Valid @RequestBody SendMessageRequest request) {
		ChatMessage message = chatSender.send(memberId, planId, request.message());
		return ResponseEntity.accepted()
			.location(URI.create("/api/trips/plans/" + planId + "/chat/messages/" + message.getId()))
			.body(ChatMapper.toMessageResponse(message));
	}

	@GetMapping
	public ResponseEntity<CursorResponse<MessageResponse>> messages(@AuthenticationPrincipal Long memberId, @PathVariable long planId,
		@RequestParam(defaultValue = "9223372036854775807") @Positive long before,
		@RequestParam(defaultValue = "20") @Min(1) @Max(50) int size) {
		var result = chatFinder.findMessages(memberId, planId, before, size);
		return ResponseEntity.ok(new CursorResponse<>(result.content().stream()
			.map(ChatMapper::toMessageResponse).toList(), result.nextCursor(), result.hasNext()));
	}

	@GetMapping("/{messageId}")
	public ResponseEntity<MessageResponse> message(@AuthenticationPrincipal Long memberId, @PathVariable long planId,
		@PathVariable long messageId) {
		return ResponseEntity.ok(ChatMapper.toMessageResponse(chatFinder.findMessage(memberId, planId, messageId)));
	}

	@GetMapping(path = "/{messageId}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public ResponseEntity<SseEmitter> events(@AuthenticationPrincipal Long memberId, @PathVariable long planId,
		@PathVariable long messageId) {
		return ResponseEntity.ok().cacheControl(CacheControl.noStore())
			.body(chatMessageStream.subscribe(memberId, planId, messageId));
	}

}
