package com.njoytrip.adapter.integration.search;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.text.Normalizer;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import com.njoytrip.application.attraction.provider.AttractionCandidateFinder;
import com.njoytrip.application.attraction.provider.AttractionCandidateFinder.Ranking;
import com.njoytrip.application.attraction.provider.AttractionSearch.Area;
import com.njoytrip.application.attraction.provider.AttractionSearch.Criteria;
import com.njoytrip.application.common.BusinessException;
import com.njoytrip.domain.attraction.Coordinate;
import com.njoytrip.domain.attraction.enums.AttractionType;

class ElasticsearchAttractionSearchTest {

	private static final String URL = "http://localhost:9200/njoytrip-attractions/_search";
	private static final String HIT = """
		{"_source":{"attractionId":41,"name":"서울숲","address":"서울특별시 성동구","type":"TOURIST_SPOT",
		"location":{"lat":37.54,"lon":127.03}},"sort":[0.6,41]}
		""";
	private final RestClient.Builder builder = RestClient.builder().baseUrl("http://localhost:9200");
	private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
	private final ElasticsearchAttractionSearch search = new ElasticsearchAttractionSearch(builder.build());

	@Test
	void boostsExactNamesInPlaceInfoSearches() {
		server.expect(requestTo(URL))
			.andExpect(jsonPath("$.query.bool.must.bool.should.constant_score.boost").value(80))
			.andExpect(jsonPath("$.query.bool.must.bool.should.constant_score.filter.match['name.compact'].query").value("서울숲"))
			.andRespond(withSuccess(hits(HIT), MediaType.APPLICATION_JSON));

		var criteria = new AttractionCandidateFinder.Criteria("서울숲", "서울", null, 6, false, Ranking.PLACE_NAME);
		assertThat(search.findCandidateIds(criteria, 20)).containsExactly(41L);
		server.verify();
	}

	@Test
	void boostsDescriptionsAndKeepsTheTypeFilterForSemanticSearches() {
		server.expect(requestTo(URL))
			.andExpect(jsonPath("$.query.bool.must.bool.should[1].match.description.boost").value(3))
			.andExpect(jsonPath("$.query.bool.filter.bool.filter[0].term.type").value("CULTURAL_FACILITY"))
			.andRespond(withSuccess(hits(HIT), MediaType.APPLICATION_JSON));

		var criteria = new AttractionCandidateFinder.Criteria("비 오는 날 가족 전시", "서울",
			AttractionType.CULTURAL_FACILITY, 6, false, Ranking.SEMANTIC);
		assertThat(search.findCandidateIds(criteria, 20)).containsExactly(41L);
		server.verify();
	}

	@Test
	void searchesWithinLandmarkRadiusAndUsesCafePreferencesForRanking() {
		server.expect(requestTo(URL))
			.andExpect(jsonPath("$.query.bool.filter[0].bool.filter[0].term.type").value("RESTAURANT"))
			.andExpect(jsonPath("$.query.bool.filter[1].geo_distance.distance").value("2km"))
			.andExpect(jsonPath("$.query.bool.filter[1].geo_distance.location.lat").value(35.83))
			.andExpect(jsonPath("$.query.bool.filter[2].bool.should[0].multi_match.query").value("카페"))
			.andExpect(jsonPath("$.query.bool.should.bool.should[1].match.description.query").value("분위기 좋은 카페"))
			.andRespond(withSuccess(hits(HIT), MediaType.APPLICATION_JSON));

		var criteria = new AttractionCandidateFinder.Criteria("분위기 좋은 카페", "경주",
			AttractionType.RESTAURANT, 10, false, Ranking.SEMANTIC, null, new Coordinate(35.83, 129.21), true);
		assertThat(search.findCandidateIds(criteria, 30)).containsExactly(41L);
		server.verify();
	}

	@Test
	void ordersSpatialResultsByDistanceWhenNearestWasRequested() {
		server.expect(requestTo(URL))
			.andExpect(jsonPath("$.query.bool.filter[1].geo_distance.distance").value("2km"))
			.andExpect(jsonPath("$.sort[0]._geo_distance.location.lat").value(35.83))
			.andExpect(jsonPath("$.sort[0]._geo_distance.order").value("asc"))
			.andRespond(withSuccess(hits(HIT), MediaType.APPLICATION_JSON));
		var criteria = new AttractionCandidateFinder.Criteria("전시관", "경주", AttractionType.CULTURAL_FACILITY,
			10, false, Ranking.NEAREST, null, new Coordinate(35.83, 129.21), false);
		assertThat(search.findCandidateIds(criteria, 30)).containsExactly(41L);
		server.verify();
	}

	@Test
	void suggestsPlaceNamesAndAddresses() {
		server.expect(requestTo(URL))
			.andExpect(jsonPath("$.query.bool.must_not[0].term.type").value("FESTIVAL"))
			.andExpect(jsonPath("$.query.bool.should[0].multi_match.type").value("bool_prefix"))
			.andExpect(jsonPath("$.query.bool.should[0].multi_match.fields[3]").value("addressSuggest"))
			.andExpect(jsonPath("$.query.bool.should[1].match_bool_prefix['name.compact']").value("서우숲"))
			.andExpect(jsonPath("$.query.bool.should[4].fuzzy.nameJamo.value").value("서우숲"))
			.andRespond(withSuccess(hits(HIT), MediaType.APPLICATION_JSON));

		var results = search.suggest("서우숲", null);

		assertThat(results).singleElement().satisfies(result -> {
			assertThat(result.name()).isEqualTo("서울숲");
			assertThat(result.address()).isEqualTo("서울특별시 성동구");
		});
		server.verify();
	}

	@Test
	void searchesByKeywordAndReturnsCursor() {
		server.expect(requestTo(URL))
			.andExpect(jsonPath("$.query.bool.must_not[0].term.type").value("FESTIVAL"))
			.andExpect(jsonPath("$.query.bool.filter[0].term.type").value("TOURIST_SPOT"))
			.andExpect(jsonPath("$.query.bool.filter[1].geo_bounding_box").doesNotExist())
			.andExpect(jsonPath("$.query.bool.filter[1].geo_distance.location.lat").value(37.5))
			.andExpect(jsonPath("$.query.bool.filter[1].geo_distance.distance").value(org.hamcrest.Matchers.startsWith("106.")))
			.andExpect(jsonPath("$.query.bool.must[0].bool.should[0].multi_match.query").value("서우숲"))
			.andExpect(jsonPath("$.query.bool.must[0].bool.should[0].multi_match.fields[3]").value("description^0.5"))
			.andExpect(jsonPath("$.query.bool.must[0].bool.should[1].match['name.compact'].query").value("서우숲"))
			.andExpect(jsonPath("$.query.bool.must[0].bool.should[4].fuzzy.nameJamo.fuzziness").value(1))
			.andExpect(jsonPath("$.query.bool.must[0].bool.should[5].match['name.typoPrefix'].max_expansions").value(15))
			.andExpect(jsonPath("$.size").value(2))
			.andRespond(withSuccess(hits(HIT + "," + HIT), MediaType.APPLICATION_JSON));

		var page = search.find(new Criteria("서우숲", AttractionType.TOURIST_SPOT,
			new Area(38, 37, 128, 127, 37.5, 127.5), null, 1));

		assertThat(page.hasNext()).isTrue();
		assertThat(page.nextCursor()).isEqualTo("0.6,41");
		assertThat(page.content()).singleElement().satisfies(result -> assertThat(result.distanceKm()).isEqualTo(0.6));
		server.verify();
	}


	@Test
	void suggestsLongerNamesWithATypo() {
		server.expect(requestTo(URL))
			.andExpect(jsonPath("$.query.bool.should[5].match['name.typoPrefix'].query").value("롯때월드"))
			.andExpect(jsonPath("$.query.bool.should[5].match['name.typoPrefix'].fuzziness").value(1))
			.andRespond(withSuccess(hits(""), MediaType.APPLICATION_JSON));

		search.suggest("롯때 월드", null);

		server.verify();
	}

	@Test
	void searchesWithAnAddressTypoAndKeyword() {
		server.expect(requestTo(URL))
			.andExpect(jsonPath("$.query.bool.must[0].bool.should[6].bool.must[0].dis_max.queries[1].fuzzy.addressJamo.value")
				.value("공능동"))
			.andExpect(jsonPath("$.query.bool.must[0].bool.should[6].bool.must[1].multi_match.query").value("카페"))
			.andRespond(withSuccess(hits(""), MediaType.APPLICATION_JSON));

		search.find(new Criteria("공능동 카페", null, null, null, 20));

		server.verify();
	}

	@Test
	void suggestsAddressesWithATypo() {
		server.expect(requestTo(URL))
			.andExpect(jsonPath("$.query.bool.should[6].bool.must[0].dis_max.queries[1].fuzzy.addressJamo.fuzziness").value(1))
			.andExpect(jsonPath("$.query.bool.should[6].bool.must[1]").doesNotExist())
			.andRespond(withSuccess(hits(""), MediaType.APPLICATION_JSON));

		search.suggest("동일료180길", null);

		server.verify();
	}

	@ParameterizedTest
	@ValueSource(strings = {"공능", "속쵸", "헤운"})
	void searchesAndSuggestsTwoSyllableAddressTypos(String query) {
		String expected = Normalizer.normalize(query, Normalizer.Form.NFD);
		server.expect(requestTo(URL))
			.andExpect(jsonPath("$.query.bool.must[0].bool.should[3].fuzzy.addressPrefixJamo.value")
				.value(expected))
			.andRespond(withSuccess(hits(""), MediaType.APPLICATION_JSON));
		server.expect(requestTo(URL))
			.andExpect(jsonPath("$.query.bool.should[3].fuzzy.addressPrefixJamo.fuzziness")
				.value(1))
			.andRespond(withSuccess(hits(""), MediaType.APPLICATION_JSON));

		search.find(new Criteria(query, null, null, null, 20));
		search.suggest(query, null);

		server.verify();
	}

	@Test
	void indexesAddressPrefixesAcrossRegionsAndRoads() {
		assertThat(ElasticsearchAttractionSearch.addressPrefixJamo("강원특별자치도 속초시 엑스포로 31 (교동)"))
			.containsExactly("강원", "속초", "엑스", "교동");
	}

	@Test
	void setsAFiveKilometerMinimumForKeywordSearch() {
		server.expect(requestTo(URL))
			.andExpect(jsonPath("$.query.bool.filter[0].geo_distance.distance").value("5.0km"))
			.andExpect(jsonPath("$.query.bool.filter[1]").doesNotExist())
			.andExpect(jsonPath("$.query.bool.must[0].bool.should[4]").doesNotExist())
			.andRespond(withSuccess(hits(HIT), MediaType.APPLICATION_JSON));

		search.find(new Criteria("공원", null, new Area(37.551, 37.549, 127.041, 127.039, 37.55, 127.04), null, 20));

		server.verify();
	}

	@Test
	void ordersViewportResultsByCenterAndContinuesAfterCursor() {
		server.expect(requestTo(URL))
			.andExpect(jsonPath("$.query.bool.filter[0].geo_bounding_box.location.top_left.lat").value(38))
			.andExpect(jsonPath("$.query.bool.filter[1]").doesNotExist())
			.andExpect(jsonPath("$.sort[0]._geo_distance.location.lat").value(37.5))
			.andExpect(jsonPath("$.sort[0]._geo_distance.order").value("asc"))
			.andExpect(jsonPath("$.search_after[0]").value(0.3))
			.andExpect(jsonPath("$.search_after[1]").value(52))
			.andRespond(withSuccess(hits(HIT), MediaType.APPLICATION_JSON));

		var page = search.find(new Criteria("", null, new Area(38, 37, 128, 127, 37.5, 127), "0.3,52", 20));

		assertThat(page.hasNext()).isFalse();
		assertThat(page.nextCursor()).isNull();
		assertThat(page.content()).singleElement().satisfies(result -> assertThat(result.distanceKm()).isEqualTo(0.6));
		server.verify();
	}

	@Test
	void searchesNationwideByRelevance() {
		server.expect(requestTo(URL))
			.andExpect(jsonPath("$.sort[0]._score").value("desc"))
			.andRespond(withSuccess(hits(HIT), MediaType.APPLICATION_JSON));

		var page = search.find(new Criteria("", null, null, null, 20));

		assertThat(page.content()).singleElement().satisfies(result -> assertThat(result.distanceKm()).isNull());
		server.verify();
	}

	@ParameterizedTest
	@ValueSource(strings = {"bad", "broken,2", "NaN,1", "-1,1", "1,0", "Infinity,1"})
	void rejectsInvalidCursor(String cursor) {
		assertThatThrownBy(() -> search.find(new Criteria("", null, null, cursor, 20)))
			.isInstanceOf(BusinessException.class);
	}

	private String hits(String items) {
		return "{\"hits\":{\"hits\":[" + items + "]}}";
	}
}
