package com.njoytrip.adapter.integration.batch.embedding;

import java.util.Map;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.batch.core.listener.StepExecutionListener;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.batch.infrastructure.item.Chunk;
import org.springframework.batch.infrastructure.item.ItemWriter;
import org.springframework.http.MediaType;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@RequiredArgsConstructor
class AttractionVectorWriter implements ItemWriter<AttractionEmbeddingSource>, StepExecutionListener {

	static final String MODEL = "bge-m3:567m";
	static final String INDEX = "njoytrip-attraction-vectors-bge-m3-v1";
	static final int DIMENSIONS = 1024;

	private static final MediaType NDJSON = MediaType.parseMediaType("application/x-ndjson");

	private final EmbeddingModel embeddingModel;
	private final RestClient indexClient;
	private final JsonMapper jsonMapper;

	@Override
	public void beforeStep(StepExecution stepExecution) {
		try {
			indexClient.head().uri("/{index}", INDEX).retrieve().toBodilessEntity();
		} catch (HttpClientErrorException.NotFound exception) {
			createIndex();
		}
	}

	@Override
	public void write(Chunk<? extends AttractionEmbeddingSource> chunk) {
		var attractions = chunk.getItems();
		var vectors = embeddingModel.embed(attractions.stream().map(AttractionEmbeddingSource::embeddingText).toList());
		if (vectors.size() != attractions.size()) {
			throw new IllegalStateException("임베딩 응답 건수가 요청 건수와 다릅니다.");
		}

		var body = new StringBuilder();
		for (int i = 0; i < attractions.size(); i++) {
			var attraction = attractions.get(i);
			float[] vector = vectors.get(i);
			if (vector.length != DIMENSIONS) {
				throw new IllegalStateException("임베딩 벡터의 차원이 인덱스 설정과 다릅니다.");
			}
			appendDocument(body, attraction, vector);
		}

		JsonNode result = indexClient.post().uri("/{index}/_bulk", INDEX)
			.contentType(NDJSON).body(body.toString()).retrieve().body(JsonNode.class);
		if (result == null || !result.path("errors").isBoolean() || result.path("errors").asBoolean()
			|| result.path("items").size() != attractions.size()) {
			throw new IllegalStateException("관광지 벡터 일괄 색인에 실패했습니다.");
		}
	}

	private void appendDocument(StringBuilder body, AttractionEmbeddingSource attraction, float[] vector) {
		body.append(jsonMapper.writeValueAsString(Map.of("index", Map.of("_id", Long.toString(attraction.id()))))).append('\n');
		body.append(jsonMapper.writeValueAsString(Map.of("attractionId", attraction.id(), "type", attraction.type(),
			"address", attraction.address(), "embedding", vector))).append('\n');
	}

	private void createIndex() {
		var fields = Map.of(
			"attractionId", Map.of("type", "long"),
			"type", Map.of("type", "keyword"),
			"address", Map.of("type", "keyword"),
			"embedding", Map.of("type", "dense_vector", "dims", DIMENSIONS, "index", true, "similarity", "cosine"));
		indexClient.put().uri("/{index}", INDEX).contentType(MediaType.APPLICATION_JSON)
			.body(Map.of("settings", Map.of("number_of_replicas", 0),
				"mappings", Map.of("_meta", Map.of("embeddingModel", MODEL), "properties", fields)))
			.retrieve().toBodilessEntity();
	}
}
