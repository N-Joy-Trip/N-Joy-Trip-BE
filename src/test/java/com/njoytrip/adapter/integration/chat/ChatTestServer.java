package com.njoytrip.adapter.integration.chat;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import org.springframework.ai.chat.client.ChatClient;

import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

final class ChatTestServer implements AutoCloseable {

	static final String PATH = "/gmsapi/api.openai.com/v1/chat/completions";
	private final HttpServer server;
	private final JsonMapper jsonMapper;
	private volatile JsonNode request;
	private volatile String authorization;

	ChatTestServer(JsonMapper jsonMapper) throws IOException {
		this.jsonMapper = jsonMapper;
		server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		server.start();
	}

	ChatClient client(String model) {
		var endpoint = URI.create(baseUrl() + PATH);
		return ChatClientFactory.createClient(endpoint, model, "test", jsonMapper);
	}

	String baseUrl() {
		return "http://127.0.0.1:" + server.getAddress().getPort();
	}

	void respond(int status, String body) {
		respond(PATH, status, body);
	}

	void respond(String path, int status, String body) {
		server.createContext(path, exchange -> {
			try (exchange) {
				request = jsonMapper.readTree(exchange.getRequestBody());
				authorization = exchange.getRequestHeaders().getFirst("Authorization");
				byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
				exchange.getResponseHeaders().set("Content-Type", "application/json");
				exchange.sendResponseHeaders(status, bytes.length);
				exchange.getResponseBody().write(bytes);
			}
		});
	}

	void stream(String first, String rest, Runnable beforeRest) {
		server.createContext(PATH, exchange -> {
			try (exchange) {
				request = jsonMapper.readTree(exchange.getRequestBody());
				exchange.getResponseHeaders().set("Content-Type", "text/event-stream");
				exchange.sendResponseHeaders(200, 0);
				var output = exchange.getResponseBody();
				output.write(first.getBytes(StandardCharsets.UTF_8));
				output.flush();
				beforeRest.run();
				output.write(rest.getBytes(StandardCharsets.UTF_8));
			}
		});
	}

	void completion(String content) {
		completion("stop", Map.of("content", content));
	}

	void completion(String reason, Map<String, Object> fields) {
		var message = new java.util.HashMap<>(fields);
		message.put("role", "assistant");
		var choice = Map.of("index", 0, "finish_reason", reason, "message", message);
		respond(200, jsonMapper.writeValueAsString(Map.of("id", "test-completion", "object", "chat.completion",
			"created", 1700000000, "model", "test-model", "choices", List.of(choice))));
	}

	JsonNode request() {
		return request;
	}

	String authorization() {
		return authorization;
	}

	@Override
	public void close() {
		server.stop(0);
	}
}
