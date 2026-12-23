package com.njoytrip.adapter.integration.search;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.retry.NonTransientAiException;
import org.springframework.ai.retry.TransientAiException;
import org.springframework.http.MediaType;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import com.njoytrip.application.attraction.AttractionRegion;
import com.njoytrip.application.attraction.provider.AttractionCandidateFinder.Criteria;
import com.njoytrip.application.attraction.required.AttractionVectorSearchIndex;
import com.openai.errors.OpenAIException;

import lombok.RequiredArgsConstructor;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@RequiredArgsConstructor
public class AttractionVectorIndex implements AttractionVectorSearchIndex {

	public static final String MODEL = "bge-m3:567m";
	public static final int DIMENSIONS = 1024;
	public static final String INDEX = "njoytrip-attraction-vectors-bge-m3-v2";

	private static final MediaType NDJSON = MediaType.parseMediaType("application/x-ndjson");

	private final Engine engine;
	private final EmbeddingModel embeddingModel;
	private final RestClient searchClient;
	private final RestClient indexClient;
	private final JsonMapper jsonMapper;
	private final String index;
	private final String model;

	public AttractionVectorIndex(Engine engine, EmbeddingModel embeddingModel, RestClient searchClient,
		RestClient indexClient, JsonMapper jsonMapper) {
		this(engine, embeddingModel, searchClient, indexClient, jsonMapper, INDEX, MODEL);
	}

	@Override
	public List<Long> findCandidateIds(Criteria criteria, int size) {
		return searchCandidates(criteria, size, null);
	}

	@Override
	public List<Long> findCandidateIds(Criteria criteria, int size, List<Long> eligibleIds) {
		if (eligibleIds.isEmpty()) {
			return List.of();
		}
		return searchCandidates(criteria, size, eligibleIds);
	}

	private List<Long> searchCandidates(Criteria criteria, int size, List<Long> eligibleIds) {
		try {
			float[] vector = embeddingModel.embed(AttractionRegion.semanticQuery(criteria.query(), criteria.region()));
			if (vector.length != DIMENSIONS) {
				throw new Unavailable(new IllegalStateException("관광지 검색용 벡터의 차원이 올바르지 않습니다."));
			}
			var filter = AttractionCandidateFilters.filter(criteria);
			if (eligibleIds != null) {
				filter = Map.of("bool", Map.of("filter", List.of(filter, Map.of("terms", Map.of("attractionId", eligibleIds)))));
			}
			JsonNode result = searchClient.post().uri("/{index}/_search", index).contentType(MediaType.APPLICATION_JSON)
				.body(searchBody(vector, filter, size)).retrieve().body(JsonNode.class);
			if (result == null || !result.path("hits").path("hits").isArray()) {
				throw new Unavailable(new IllegalStateException("관광지 벡터 검색 응답 형식이 올바르지 않습니다."));
			}
			List<Long> ids = new ArrayList<>();
			result.path("hits").path("hits").forEach(hit -> ids.add(hit.path("_source").path("attractionId").asLong()));
			return ids;
		} catch (RestClientException | NonTransientAiException | TransientAiException | OpenAIException exception) {
			throw new Unavailable(exception);
		}
	}

	public void ensureExists() {
		try {
			indexClient.head().uri("/{index}", index).retrieve().toBodilessEntity();
		} catch (HttpClientErrorException.NotFound exception) {
			createIndex();
		}
	}

	public void upsert(List<Document> documents) {
		var body = new StringBuilder();
		for (var document : documents) {
			body.append(jsonMapper.writeValueAsString(Map.of("index", Map.of("_id", Long.toString(document.attractionId()))))).append('\n');
			body.append(jsonMapper.writeValueAsString(Map.of("attractionId", document.attractionId(), "type", document.type(),
				"address", document.address(), "addressJamo", ElasticsearchAttractionSearch.addressJamo(document.address()),
				"embedding", document.embedding()))).append('\n');
		}
		JsonNode result = indexClient.post().uri("/{index}/_bulk", index)
			.contentType(NDJSON).body(body.toString().getBytes(StandardCharsets.UTF_8)).retrieve().body(JsonNode.class);
		if (result == null || !result.path("errors").isBoolean() || result.path("errors").asBoolean()
			|| result.path("items").size() != documents.size()) {
			throw new IllegalStateException("관광지 벡터 일괄 색인에 실패했습니다.");
		}
	}

	private Map<String, Object> searchBody(float[] vector, Map<String, Object> filter, int size) {
		if (engine == Engine.OPENSEARCH) {
			var knn = Map.of("knn", Map.of("embedding", Map.of("vector", vector, "k", size, "filter", filter)));
			return Map.of("size", size, "_source", List.of("attractionId"), "query", knn);
		}
		var knn = Map.of("field", "embedding", "query_vector", vector, "k", size,
			"num_candidates", size * 4, "filter", filter);
		return Map.of("size", size, "_source", List.of("attractionId"), "knn", knn);
	}

	private void createIndex() {
		var fields = Map.of(
			"attractionId", Map.of("type", "long"),
			"type", Map.of("type", "keyword"),
			"address", Map.of("type", "keyword"),
			"addressJamo", Map.of("type", "keyword", "doc_values", false),
			"embedding", vectorMapping());
		var settings = engine == Engine.OPENSEARCH
			? Map.of("number_of_replicas", 0, "index.knn", true)
			: Map.of("number_of_replicas", 0);
		indexClient.put().uri("/{index}", index).contentType(MediaType.APPLICATION_JSON)
			.body(Map.of("settings", settings,
				"mappings", Map.of("_meta", Map.of("embeddingModel", model), "properties", fields)))
			.retrieve().toBodilessEntity();
	}

	private Map<String, Object> vectorMapping() {
		if (engine == Engine.OPENSEARCH) {
			return Map.of("type", "knn_vector", "dimension", DIMENSIONS,
				"method", Map.of("name", "hnsw", "engine", "lucene", "space_type", "cosinesimil"));
		}
		return Map.of("type", "dense_vector", "dims", DIMENSIONS, "index", true, "similarity", "cosine");
	}

	public enum Engine {
		ELASTICSEARCH, OPENSEARCH
	}

	public record Document(long attractionId, String type, String address, float[] embedding) {
	}
}
