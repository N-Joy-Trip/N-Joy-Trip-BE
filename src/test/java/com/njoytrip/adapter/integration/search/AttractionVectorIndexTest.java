package com.njoytrip.adapter.integration.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.hasItem;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withResourceNotFound;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.njoytrip.adapter.integration.search.AttractionVectorIndex.Engine;
import com.njoytrip.application.attraction.provider.AttractionCandidateFinder.Criteria;
import com.njoytrip.application.attraction.required.AttractionVectorSearchIndex.Unavailable;
import com.njoytrip.domain.attraction.enums.AttractionType;

import tools.jackson.databind.json.JsonMapper;

class AttractionVectorIndexTest {

	@ParameterizedTest
	@EnumSource(Engine.class)
	void filtersBeforeRanking(Engine engine) {
		var builder = RestClient.builder().baseUrl("http://localhost:9200");
		var server = MockRestServiceServer.bindTo(builder).build();
		var restClient = builder.build();
		EmbeddingModel embeddingModel = mock(EmbeddingModel.class);
		var index = new AttractionVectorIndex(engine, embeddingModel, restClient, restClient, JsonMapper.builder().build());
		var criteria = new Criteria("속초에서 비 오는 날 갈 곳", "속초", AttractionType.CULTURAL_FACILITY, 5);
		given(embeddingModel.embed("비 오는 날 갈 곳")).willReturn(new float[AttractionVectorIndex.DIMENSIONS]);
		String knnPath = "$.knn";
		if (engine == Engine.OPENSEARCH) {
			knnPath = "$.query.knn.embedding";
		}
		server.expect(requestTo("http://localhost:9200/" + AttractionVectorIndex.INDEX + "/_search"))
			.andExpect(jsonPath(knnPath + ".k").value(20))
			.andExpect(jsonPath(knnPath + ".filter.bool.filter[0].term.type").value("CULTURAL_FACILITY"))
			.andExpect(jsonPath(knnPath + ".filter.bool.filter[1].terms.addressJamo")
				.value(hasItem(ElasticsearchAttractionSearch.nameJamo("속초시"))))
			.andExpect(jsonPath("$._source[0]").value("attractionId"))
			.andRespond(withSuccess("""
				{"hits":{"hits":[{"_source":{"attractionId":42}}]}}
				""", MediaType.APPLICATION_JSON));

		assertThat(index.findCandidateIds(criteria, 20)).containsExactly(42L);
		server.verify();
	}

	@ParameterizedTest
	@EnumSource(Engine.class)
	void appliesSpatialIdConstraintsBeforeSelectingVectorNeighbors(Engine engine) {
		var embedding = mock(EmbeddingModel.class);
		var builder = RestClient.builder().baseUrl("http://localhost:9200");
		var server = MockRestServiceServer.bindTo(builder).build();
		var index = new AttractionVectorIndex(engine, embedding, builder.build(), null, JsonMapper.builder().build());
		var criteria = new Criteria("카페", null, null, 10);
		assertThat(index.findCandidateIds(criteria, 20, List.of())).isEmpty();
		given(embedding.embed("카페")).willReturn(new float[AttractionVectorIndex.DIMENSIONS]);
		String knn = engine == Engine.OPENSEARCH ? "$.query.knn.embedding" : "$.knn";
		server.expect(requestTo("http://localhost:9200/" + AttractionVectorIndex.INDEX + "/_search"))
			.andExpect(jsonPath(knn + ".filter.bool.filter[1].terms.attractionId[0]").value(41))
			.andRespond(withSuccess("{\"hits\":{\"hits\":[{\"_source\":{\"attractionId\":41}}]}}", MediaType.APPLICATION_JSON));

		assertThat(index.findCandidateIds(criteria, 20, List.of(41L))).containsExactly(41L);
		server.verify();
	}

	@Test
	void rejectsAnEmbeddingFromAnIncompatibleModelBeforeSearch() {
		var embedding = mock(EmbeddingModel.class);
		given(embedding.embed("실내 전시")).willReturn(new float[768]);
		var index = new AttractionVectorIndex(Engine.OPENSEARCH, embedding, null, null, JsonMapper.builder().build());
		var criteria = new Criteria("실내 전시", null, null, 5);

		assertThatThrownBy(() -> index.findCandidateIds(criteria, 20)).isInstanceOf(Unavailable.class);
	}

	@Test
	void recordsTheModelInItsOwnVectorIndex() {
		var builder = RestClient.builder().baseUrl("http://localhost:9200");
		var server = MockRestServiceServer.bindTo(builder).build();
		var client = builder.build();
		var index = new AttractionVectorIndex(Engine.OPENSEARCH, mock(EmbeddingModel.class), client, client,
			JsonMapper.builder().build(), ProductionVectorSearchConfig.INDEX, ProductionVectorSearchConfig.MODEL);
		String url = "http://localhost:9200/" + ProductionVectorSearchConfig.INDEX;
		server.expect(requestTo(url)).andRespond(withResourceNotFound());
		server.expect(requestTo(url))
			.andExpect(jsonPath("$.mappings._meta.embeddingModel").value(ProductionVectorSearchConfig.MODEL))
			.andRespond(withSuccess("{\"acknowledged\":true}", MediaType.APPLICATION_JSON));

		index.ensureExists();

		server.verify();
	}

	@ParameterizedTest
	@EnumSource(Engine.class)
	void createsMatchingVectorSchema(Engine engine) {
		var builder = RestClient.builder().baseUrl("http://localhost:9200");
		var server = MockRestServiceServer.bindTo(builder).build();
		var restClient = builder.build();
		var index = new AttractionVectorIndex(engine, mock(EmbeddingModel.class), restClient, restClient, JsonMapper.builder().build());
		String url = "http://localhost:9200/" + AttractionVectorIndex.INDEX;
		server.expect(requestTo(url)).andRespond(withResourceNotFound());
		var create = server.expect(requestTo(url))
			.andExpect(jsonPath("$.mappings.properties.addressJamo.type").value("keyword"));
		if (engine == Engine.OPENSEARCH) {
			create.andExpect(jsonPath("$.settings['index.knn']").value(true))
				.andExpect(jsonPath("$.mappings.properties.embedding.method.engine").value("lucene"))
				.andExpect(jsonPath("$.mappings.properties.embedding.dimension").value(1024));
		} else {
			create.andExpect(jsonPath("$.mappings.properties.embedding.dims").value(1024));
		}
		create.andRespond(withSuccess("""
			{"acknowledged":true}
			""", MediaType.APPLICATION_JSON));

		index.ensureExists();

		server.verify();
	}
}
