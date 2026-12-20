package com.njoytrip.adapter.integration.batch.article;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.net.URI;
import java.time.Duration;
import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class TravelArticleClientTest {

	private static final String COT_ID = "d33a8035-e265-4729-b252-fbd3c375e548";

	private final TravelArticleProperties properties = new TravelArticleProperties(
		URI.create("https://example.test/articles.xml"), URI.create("https://example.test/call"),
		URI.create("https://example.test/article"), URI.create("https://example.test/img/call"), "TEST_DETAIL", "test-type",
		Duration.ofSeconds(5), Duration.ofSeconds(15));
	private final RestClient.Builder builder = RestClient.builder();
	private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
	private final TravelArticleClient client = new TravelArticleClient(properties, builder.build());

	@Test
	void readsSitemapAndArticleDetail() {
		server.expect(requestTo(properties.sitemapUrl()))
			.andRespond(withSuccess("""
				<urlset><url><loc>%s?cotid=%s</loc></url>
				<url><loc>https://example.test/about</loc></url></urlset>
				""".formatted(properties.articleUrl(), COT_ID), MediaType.APPLICATION_XML));
		server.expect(requestTo(properties.detailUrl()))
			.andExpect(content().string("cmd=TEST_DETAIL&cotid=" + COT_ID + "&otdid=test-type"))
			.andRespond(withSuccess("""
				{"body":{"detail":{"title":"경기도 광주 여행","createTime":"20170522125727",
				"imgPath":"5679ee3e-5b7a-4052-929d-4d846a2bfa8f"},"subArticle":[{"articleTitle":"<b>곤지암도자공원</b>"},
				{"articleTitle":" "},{"articleBody":"사진"}]}}
				""", MediaType.APPLICATION_JSON));

		assertThat(client.listCotIds()).containsExactly(COT_ID);
		TravelArticle article = client.fetch(COT_ID);
		assertThat(article.cotId()).isEqualTo(COT_ID);
		assertThat(article.url()).isEqualTo("https://example.test/article?cotid=" + COT_ID);
		assertThat(article.title()).isEqualTo("경기도 광주 여행");
		assertThat(article.imageUrl()).isEqualTo(
			"https://example.test/img/call?cmd=VIEW&id=5679ee3e-5b7a-4052-929d-4d846a2bfa8f");
		assertThat(article.publishedAt()).isEqualTo(LocalDateTime.of(2017, 5, 22, 12, 57, 27));
		assertThat(article.placeHeadings()).containsExactly("곤지암도자공원");
		server.verify();
	}

	@Test
	void rejectsSitemapWithDoctype() {
		server.expect(requestTo(properties.sitemapUrl()))
			.andRespond(withSuccess("<!DOCTYPE urlset><urlset/>", MediaType.APPLICATION_XML));

		assertThatThrownBy(client::listCotIds)
			.isInstanceOf(IllegalStateException.class).hasMessageContaining("사이트맵");
	}

	@ParameterizedTest
	@ValueSource(strings = {"", "{}"})
	void rejectsMissingResponseBody(String json) {
		expectDetail(json);

		assertThatThrownBy(() -> client.fetch(COT_ID))
			.isInstanceOf(IllegalStateException.class).hasMessageContaining("상세 응답");
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"{\"body\":{}}",
		"{\"body\":{\"detail\":{\"createTime\":\"20170522125727\"}}}",
		"{\"body\":{\"detail\":{\"title\":\"광주 여행\"}}}"
	})
	void rejectsMissingArticleDetails(String json) {
		expectDetail(json);

		assertThatThrownBy(() -> client.fetch(COT_ID))
			.isInstanceOf(IllegalStateException.class).hasMessageContaining("상세 정보");
	}

	@Test
	void readsArticleWithoutSections() {
		expectDetail("""
			{"body":{"detail":{"title":"광주 여행","createTime":"20170522125727"}}}
			""");

		var article = client.fetch(COT_ID);
		assertThat(article.placeHeadings()).isEmpty();
		assertThat(article.imageUrl()).isNull();
	}

	private void expectDetail(String json) {
		server.expect(requestTo(properties.detailUrl()))
			.andRespond(withSuccess(json, MediaType.APPLICATION_JSON));
	}
}
