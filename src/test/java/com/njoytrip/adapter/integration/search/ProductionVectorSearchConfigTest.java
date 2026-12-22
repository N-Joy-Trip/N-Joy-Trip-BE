package com.njoytrip.adapter.integration.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;

import com.sun.net.httpserver.HttpServer;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class ProductionVectorSearchConfigTest {

	@Test
	void requiresAnHttpsEndpointAndApiKey() {
		var config = new ProductionVectorSearchConfig();
		var endpoint = URI.create("https://gms.example/v1");
		assertThat(config.attractionEmbeddingModel(endpoint, "test")).isNotNull();
		assertThatThrownBy(() -> config.attractionEmbeddingModel(endpoint, " "))
			.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> config.attractionEmbeddingModel(URI.create("http://gms.example/v1"), "test"))
			.isInstanceOf(IllegalArgumentException.class);
		assertThatThrownBy(() -> config.attractionEmbeddingModel(URI.create("https:/v1"), "test"))
			.isInstanceOf(IllegalArgumentException.class);
	}

	@Test
	void requestsGmsModelWithTheIndexDimension() throws Exception {
		var json = JsonMapper.builder().build();
		var payload = new AtomicReference<JsonNode>();
		var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
		String prefix = "/gmsapi/api.openai.com/v1";
		server.createContext(prefix + "/embeddings", exchange -> {
			try (exchange) {
				payload.set(json.readTree(exchange.getRequestBody()));
				var output = Map.of("object", "list", "model", ProductionVectorSearchConfig.MODEL,
					"data", List.of(Map.of("object", "embedding", "index", 0,
						"embedding", Collections.nCopies(AttractionVectorIndex.DIMENSIONS, 0.5))),
					"usage", Map.of("prompt_tokens", 3, "total_tokens", 3));
				byte[] bytes = json.writeValueAsString(output).getBytes(StandardCharsets.UTF_8);
				exchange.getResponseHeaders().set("Content-Type", "application/json");
				exchange.sendResponseHeaders(200, bytes.length);
				exchange.getResponseBody().write(bytes);
			}
		});
		server.start();
		try {
			var endpoint = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + prefix);
			var model = ProductionVectorSearchConfig.createModel(endpoint, "test");

			assertThat(model.embed("실내 전시")).hasSize(AttractionVectorIndex.DIMENSIONS);
			assertThat(payload.get().path("model").asString()).isEqualTo(ProductionVectorSearchConfig.MODEL);
			assertThat(payload.get().path("dimensions").asInt()).isEqualTo(AttractionVectorIndex.DIMENSIONS);
		} finally {
			server.stop(0);
		}
	}
}
