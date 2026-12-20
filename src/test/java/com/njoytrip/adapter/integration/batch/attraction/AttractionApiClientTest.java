package com.njoytrip.adapter.integration.batch.attraction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.endsWith;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import org.junit.jupiter.api.Test;

import com.njoytrip.application.attraction.required.AttractionDetailsSourceException;
import com.njoytrip.domain.attraction.OperatingInfo;
import com.njoytrip.domain.attraction.enums.AttractionType;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class AttractionApiClientTest {

	@Test
	void skipsRowsWithoutContentId() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		server.expect(requestTo(endsWith("pageNo=1"))).andRespond(withSuccess("""
			{"response":{"header":{"resultCode":"0000"},"body":{"totalCount":2,"items":{"item":[
				{"contentid":"","title":"","addr1":"","mapy":"","mapx":""},
				{"contentid":"123","title":"관광지","addr1":"부산광역시","mapy":"35.1","mapx":"129.1"}
			]}}}}
			""", MediaType.APPLICATION_JSON));

		var client = new AttractionApiClient(builder.build(), "https://example.test", "test-key");

		assertThat(client.listAttractions(TourContentType.TOURIST_SPOT)).containsOnlyKeys("123");
		server.verify();
	}
	@Test
	void readsOverviewFromDetail() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		server.expect(requestTo(endsWith("contentId=123"))).andRespond(withSuccess("""
			{"response":{"header":{"resultCode":"0000"},"body":{"items":{"item":[
				{"overview":"도심의 숲<br>산책하기 좋아요."}
			]}}}}
			""", MediaType.APPLICATION_JSON));

		var client = new AttractionApiClient(builder.build(), "https://example.test", "test-key");

		assertThat(client.findOverview("123")).contains("도심의 숲\n산책하기 좋아요.");
		server.verify();
	}

	@Test
	void readsRestaurantOperatingInfo() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		server.expect(requestTo(endsWith("contentTypeId=39&contentId=123"))).andRespond(withSuccess("""
			{"response":{"header":{"resultCode":"0000"},"body":{"items":{"item":[
				{"infocenterfood":"02-1234-5678","opentimefood":"10:00~21:00","restdatefood":"월요일","parkingfood":"주차 불가"}
			]}}}}
			""", MediaType.APPLICATION_JSON));
		var client = new AttractionApiClient(builder.build(), "https://example.test", "test-key");

		assertThat(client.findOperatingInfo("123", AttractionType.RESTAURANT))
			.contains(new OperatingInfo("02-1234-5678", "10:00~21:00", "월요일", false));
		server.verify();
	}

	@Test
	void rejectsMissingApiKey() {
		var client = new AttractionApiClient(RestClient.create(), "https://example.test", "");

		assertThatThrownBy(() -> client.findOverview("123"))
			.isInstanceOf(AttractionDetailsSourceException.class).hasMessageContaining("TOUR_API_KEY");
		assertThatThrownBy(() -> client.listAttractions(TourContentType.TOURIST_SPOT))
			.isInstanceOf(IllegalStateException.class).hasMessageContaining("TOUR_API_KEY");
	}

	@Test
	void handlesEmptyDetailResponseAndRemoteFailure() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		server.expect(requestTo(endsWith("contentId=123"))).andRespond(withSuccess("""
			{"response":{"header":{"resultCode":"0000"},"body":{"items":""}}}
			""", MediaType.APPLICATION_JSON));
		server.expect(requestTo(endsWith("contentId=456"))).andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));
		var client = new AttractionApiClient(builder.build(), "https://example.test", "test-key");

		assertThat(client.findOverview("123")).isEmpty();
		assertThatThrownBy(() -> client.findOverview("456"))
			.isInstanceOf(AttractionDetailsSourceException.class).hasMessageContaining("429");
		server.verify();
	}

	@Test
	void mapsLodgingCheckInAndCheckout() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		server.expect(requestTo(endsWith("contentTypeId=32&contentId=123"))).andRespond(withSuccess("""
			{"response":{"header":{"resultCode":"0000"},"body":{"items":{"item":[
				{"checkintime":"15:00","checkouttime":"11:00","parkinglodging":"주차장 이용 가능"}
			]}}}}
			""", MediaType.APPLICATION_JSON));
		var client = new AttractionApiClient(builder.build(), "https://example.test", "test-key");

		assertThat(client.findOperatingInfo("123", AttractionType.ACCOMMODATION))
			.contains(new OperatingInfo(null, "체크인 15:00\n체크아웃 11:00", null, true));
		server.verify();
	}

	@Test
	void readsLeisureFeesWhenIntroIsMissing() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		var emptyIntro = """
			{"response":{"header":{"resultCode":"0000"},"body":{"items":""}}}
			""";
		server.expect(requestTo(endsWith("detailIntro2?serviceKey=test-key&MobileOS=ETC&MobileApp=NJoyTrip&_type=json&contentTypeId=28&contentId=123")))
			.andRespond(withSuccess(emptyIntro, MediaType.APPLICATION_JSON));
		server.expect(requestTo(endsWith("detailInfo2?serviceKey=test-key&MobileOS=ETC&MobileApp=NJoyTrip&_type=json&contentTypeId=28&contentId=123")))
			.andRespond(withSuccess("""
				{"response":{"header":{"resultCode":"0000"},"body":{"items":{"item":[
					{"infoname":"이용요금","infotext":"5,000원"},
					{"infoname":"부대시설","infotext":"운동장"},
					{"infoname":"포인트안내","infotext":"기타"}
				]}}}}
				""", MediaType.APPLICATION_JSON));
		var client = new AttractionApiClient(builder.build(), "https://example.test", "test-key");

		var info = client.findOperatingInfo("123", AttractionType.LEISURE_SPORTS).orElseThrow();
		assertThat(info.usageFee()).isEqualTo("5,000원");
		assertThat(info.facilities()).isEqualTo("운동장");
		server.verify();
	}

	@Test
	void rejectsDuplicateIdsAndIncompletePages() {
		RestClient.Builder builder = RestClient.builder();
		MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
		var duplicate = """
			{"response":{"header":{"resultCode":"0000"},"body":{"totalCount":2,"items":{"item":[
				{"contentid":"123"},{"contentid":"123"}
			]}}}}
			""";
		server.expect(requestTo(endsWith("pageNo=1"))).andRespond(withSuccess(duplicate, MediaType.APPLICATION_JSON));
		var incomplete = """
			{"response":{"header":{"resultCode":"0000"},"body":{"totalCount":2,"items":{"item":[
				{"contentid":"123"}
			]}}}}
			""";
		server.expect(requestTo(endsWith("pageNo=1"))).andRespond(withSuccess(incomplete, MediaType.APPLICATION_JSON));
		var client = new AttractionApiClient(builder.build(), "https://example.test", "test-key");

		assertThatThrownBy(() -> client.listAttractions(TourContentType.RESTAURANT))
			.isInstanceOf(IllegalStateException.class).hasMessageContaining("중복");
		assertThatThrownBy(() -> client.listAttractions(TourContentType.RESTAURANT))
			.isInstanceOf(IllegalStateException.class).hasMessageContaining("전체 건수");
		server.verify();
	}

}
