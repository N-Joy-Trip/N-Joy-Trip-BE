package com.njoytrip.adapter.integration.search;

import static com.njoytrip.adapter.integration.search.ElasticsearchAttractionSearch.ALIAS;
import static com.njoytrip.adapter.integration.search.ElasticsearchAttractionSearch.addressJamo;
import static com.njoytrip.adapter.integration.search.ElasticsearchAttractionSearch.addressPrefixJamo;
import static com.njoytrip.adapter.integration.search.ElasticsearchAttractionSearch.nameJamo;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;

import com.njoytrip.domain.attraction.enums.AttractionType;

import lombok.extern.slf4j.Slf4j;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@Component
@Slf4j
@ConditionalOnProperty(name = "attraction.search.enabled", havingValue = "true")
class ElasticsearchAttractionIndexer {

	private static final int BATCH_SIZE = 250;
	private static final MediaType NDJSON = MediaType.parseMediaType("application/x-ndjson");

	private final RestClient restClient;
	private final JdbcClient jdbcClient;
	private final JsonMapper jsonMapper;
	private final ReentrantLock indexWrites = new ReentrantLock();

	ElasticsearchAttractionIndexer(@Qualifier("attractionIndexClient") RestClient restClient,
		JdbcClient jdbcClient, JsonMapper jsonMapper) {
		this.restClient = restClient;
		this.jdbcClient = jdbcClient;
		this.jsonMapper = jsonMapper;
	}

	void rebuild() throws IOException {
		indexWrites.lock();
		try {
			rebuildIndex();
		} finally {
			indexWrites.unlock();
		}
	}

	boolean synchronize(long attractionId) {
		if (!indexWrites.tryLock()) {
			return false;
		}
		try {
			var document = jdbcClient.sql("""
				SELECT id, name, description, address, image_url, type, latitude, longitude
				FROM attraction WHERE id = :id AND type <> :excludedType
				""").param("id", attractionId).param("excludedType", AttractionType.FESTIVAL.name())
				.query(this::document).optional();
			if (document.isPresent()) {
				restClient.put().uri("/" + ALIAS + "/_doc/{id}?require_alias=true", attractionId)
					.contentType(MediaType.APPLICATION_JSON).body(document.get()).retrieve().toBodilessEntity();
			} else {
				deleteDocument(attractionId);
			}
			return true;
		} finally {
			indexWrites.unlock();
		}
	}

	private void deleteDocument(long attractionId) {
		try {
			restClient.delete().uri("/" + ALIAS + "/_doc/{id}", attractionId).retrieve().toBodilessEntity();
		} catch (HttpClientErrorException.NotFound exception) {
			if (!"not_found".equals(jsonMapper.readTree(exception.getResponseBodyAsByteArray()).path("result").asString())) {
				throw exception;
			}
		}
	}

	private void rebuildIndex() throws IOException {
		String target = ALIAS + "-" + UUID.randomUUID();
		String mapping = new ClassPathResource("search/attraction-index.json").getContentAsString(StandardCharsets.UTF_8);
		restClient.put().uri("/" + target).contentType(MediaType.APPLICATION_JSON).body(mapping).retrieve().toBodilessEntity();

		long lastId = 0;
		long count = 0;
		try {
			List<Document> documents = loadBatch(lastId);
			while (!documents.isEmpty()) {
				writeBatch(target, documents);
				count += documents.size();
				lastId = documents.getLast().attractionId();
				documents = loadBatch(lastId);
			}
			restClient.put().uri("/" + target + "/_settings").contentType(MediaType.APPLICATION_JSON)
				.body(Map.of("index", Map.of("refresh_interval", "1s"))).retrieve().toBodilessEntity();
			restClient.post().uri("/" + target + "/_refresh").retrieve().toBodilessEntity();
			verifyCount(target, count);
		} catch (RuntimeException exception) {
			try {
				restClient.delete().uri("/" + target).retrieve().toBodilessEntity();
			} catch (RuntimeException cleanupError) {
				exception.addSuppressed(cleanupError);
			}
			throw exception;
		}

		List<String> previous = currentIndices();
		List<Object> actions = new ArrayList<>();
		for (String index : previous) {
			actions.add(Map.of("remove_index", Map.of("index", index)));
		}
		actions.add(Map.of("add", Map.of("index", target, "alias", ALIAS)));
		restClient.post().uri("/_aliases").contentType(MediaType.APPLICATION_JSON).body(Map.of("actions", actions))
			.retrieve().toBodilessEntity();
		log.info("관광지 검색 인덱스 전환 완료 index={} count={}", target, count);
	}

	private List<Document> loadBatch(long lastId) {
		return jdbcClient.sql("""
			SELECT id, name, description, address, image_url, type, latitude, longitude
			FROM attraction WHERE id > :lastId AND type <> :excludedType ORDER BY id LIMIT :batchSize
			""").param("lastId", lastId).param("excludedType", AttractionType.FESTIVAL.name())
			.param("batchSize", BATCH_SIZE).query(this::document).list();
	}

	private Document document(ResultSet row, int position) throws SQLException {
		var type = AttractionType.valueOf(row.getString("type"));
		String name = row.getString("name");
		String address = row.getString("address");
		return new Document(row.getLong("id"), name, nameJamo(name), row.getString("description"), address,
			addressJamo(address), addressPrefixJamo(address), row.getString("image_url"), type, categoryName(type),
			new Point(row.getDouble("latitude"), row.getDouble("longitude")));
	}

	private void writeBatch(String target, List<Document> documents) {
		var payload = new StringBuilder();
		for (Document document : documents) {
			payload.append(jsonMapper.writeValueAsString(Map.of("index", Map.of("_id", document.attractionId())))).append('\n');
			payload.append(jsonMapper.writeValueAsString(document)).append('\n');
		}
		JsonNode response = restClient.post().uri("/" + target + "/_bulk").contentType(NDJSON)
			.body(payload.toString().getBytes(StandardCharsets.UTF_8)).retrieve().body(JsonNode.class);
		if (Objects.requireNonNull(response).path("errors").asBoolean(true)) {
			for (JsonNode operation : response.path("items")) {
				JsonNode item = operation.path("index");
				if (item.has("error")) {
					throw new IllegalStateException("관광지 검색 색인 실패 attractionId=" + item.path("_id").asString()
						+ " reason=" + item.path("error").path("reason").asString());
				}
			}
			throw new IllegalStateException("관광지 검색 색인에 실패했습니다.");
		}
	}

	private void verifyCount(String target, long expected) {
		JsonNode response = restClient.get().uri("/" + target + "/_count").retrieve().body(JsonNode.class);
		if (Objects.requireNonNull(response).path("count").asLong() != expected) {
			throw new IllegalStateException("관광지 DB와 검색 인덱스의 건수가 일치하지 않습니다.");
		}
	}

	private List<String> currentIndices() {
		try {
			JsonNode response = restClient.get().uri("/_alias/" + ALIAS).retrieve().body(JsonNode.class);
			return List.copyOf(Objects.requireNonNull(response).propertyNames());
		} catch (HttpClientErrorException.NotFound exception) {
			return List.of();
		}
	}

	private String categoryName(AttractionType type) {
		return switch (type) {
			case TOURIST_SPOT -> "관광지";
			case CULTURAL_FACILITY -> "문화시설 전시관 미술관 박물관";
			case FESTIVAL -> "축제 공연";
			case LEISURE_SPORTS -> "레포츠";
			case ACCOMMODATION -> "숙박";
			case SHOPPING -> "쇼핑";
			case RESTAURANT -> "음식점 식당";
		};
	}

	private record Document(long attractionId, String name, String nameJamo, String description, String address,
		List<String> addressJamo, List<String> addressPrefixJamo, String imageUrl,
		AttractionType type, String categoryName, Point location) {
	}

	private record Point(double lat, double lon) {
	}
}
