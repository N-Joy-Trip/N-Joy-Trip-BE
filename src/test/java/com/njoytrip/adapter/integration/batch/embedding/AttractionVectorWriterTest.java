package com.njoytrip.adapter.integration.batch.embedding;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.batch.infrastructure.item.Chunk;
import org.springframework.http.MediaType;
import org.springframework.mock.http.client.MockClientHttpRequest;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.njoytrip.adapter.integration.search.AttractionVectorIndex;

import tools.jackson.databind.json.JsonMapper;

class AttractionVectorWriterTest {

	private final EmbeddingModel embeddingModel = mock(EmbeddingModel.class);
	private final RestClient.Builder builder = RestClient.builder().baseUrl("http://localhost:9200");
	private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
	private final JsonMapper jsonMapper = JsonMapper.builder().build();
	private final RestClient restClient = builder.build();
	private final AttractionVectorIndex attractionVectorIndex =
		new AttractionVectorIndex(AttractionVectorIndex.Engine.ELASTICSEARCH, embeddingModel, restClient, restClient, jsonMapper);
	private final AttractionVectorWriter writer = new AttractionVectorWriter(embeddingModel, attractionVectorIndex);

	@Test
	void indexesByAttractionId() {
		var attraction = new AttractionEmbeddingSource(12L, "서울숲", "산책하기 좋은 공원", "TOURIST_SPOT", "서울 성동구");
		float[] vector = new float[AttractionVectorIndex.DIMENSIONS];
		vector[0] = 1;
		given(embeddingModel.embed(List.of("서울숲\n산책하기 좋은 공원"))).willReturn(List.of(vector));
		server.expect(requestTo("http://localhost:9200/" + AttractionVectorIndex.INDEX + "/_bulk"))
			.andExpect(request -> {
				String body = ((MockClientHttpRequest)request).getBodyAsString(StandardCharsets.UTF_8);
				List<String> lines = body.lines().toList();
				assertThat(lines).hasSize(2);
				assertThat(jsonMapper.readTree(lines.get(0)).path("index").path("_id").asString()).isEqualTo("12");
				var document = jsonMapper.readTree(lines.get(1));
				assertThat(document.path("type").asString()).isEqualTo("TOURIST_SPOT");
				assertThat(document.path("address").asString()).isEqualTo("서울 성동구");
				assertThat(document.path("embedding").size()).isEqualTo(AttractionVectorIndex.DIMENSIONS);
			})
			.andRespond(withSuccess("""
				{"errors":false,"items":[{"index":{"status":201}}]}
				""", MediaType.APPLICATION_JSON));

		writer.write(new Chunk<>(List.of(attraction)));

		server.verify();
	}

	@Test
	void failsOnPartialBulkError() {
		var attraction = new AttractionEmbeddingSource(12L, "서울숲", "공원", "TOURIST_SPOT", "서울 성동구");
		given(embeddingModel.embed(List.of("서울숲\n공원")))
			.willReturn(List.of(new float[AttractionVectorIndex.DIMENSIONS]));
		server.expect(requestTo("http://localhost:9200/" + AttractionVectorIndex.INDEX + "/_bulk"))
			.andRespond(withSuccess("""
				{"errors":true,"items":[{"index":{"status":400}}]}
				""", MediaType.APPLICATION_JSON));

		assertThatThrownBy(() -> writer.write(new Chunk<>(List.of(attraction))))
			.isInstanceOf(IllegalStateException.class);
		server.verify();
	}
}
