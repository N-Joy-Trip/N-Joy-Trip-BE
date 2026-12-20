package com.njoytrip.adapter.integration.article;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import com.njoytrip.NJoyTripTestConfiguration;
import com.njoytrip.application.attraction.required.ArticleRepository;
import com.njoytrip.application.attraction.required.AttractionRepository;
import com.njoytrip.application.attraction.required.AttractionArticleRepository;
import com.njoytrip.domain.attraction.Article;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.AttractionArticle;
import com.njoytrip.domain.attraction.Coordinate;
import com.njoytrip.domain.attraction.OperatingInfo;
import com.njoytrip.domain.attraction.enums.AttractionType;

@SpringBootTest
@Import(NJoyTripTestConfiguration.class)
class AttractionArticleBatchTest {

	private static final String COT_ID = "d33a8035-e265-4729-b252-fbd3c375e548";
	private static final String URL = "https://korean.visitkorea.or.kr/detail/rem_detail.do?cotid=" + COT_ID;

	@Autowired AttractionRepository attractions;
	@Autowired AttractionArticleRepository links;
	@Autowired ArticleRepository articles;
	@Autowired JdbcTemplate jdbc;
	@Autowired JobOperator jobOperator;
	@Autowired Job attractionArticleJob;
	@Autowired AttractionArticleScheduler scheduler;
	@MockitoBean TravelArticleClient client;
	private final List<Attraction> saved = new ArrayList<>();

	@AfterEach
	void cleanUp() {
		saved.forEach(attraction -> jdbc.update("delete from attraction_article where attraction_id = ?", attraction.getId()));
		saved.forEach(attractions::delete);
		jdbc.update("delete from article where url = ?", URL);
	}

	@Test
	void importsArticleAndLinksMentionedAttractions() throws Exception {
		Attraction first = attractions.save(attraction("곤지암도자공원"));
		Attraction second = attractions.save(attraction("영은미술관"));
		saved.addAll(List.of(first, second));
		given(client.listCotIds()).willReturn(List.of(COT_ID));
		given(client.fetch(COT_ID)).willReturn(source());

		scheduler.run();
		runJob();

		then(client).should().fetch(COT_ID);
		var article = articles.findByCotId(COT_ID).orElseThrow();
		assertThat(article.getUrl()).isEqualTo(URL);
		assertThat(article.getPublishedAt()).isEqualTo(source().publishedAt());
		assertThat(links.findAllByAttractionId(first.getId())).hasSize(1);
		assertThat(links.findAllByAttractionId(second.getId())).hasSize(1);
	}

	@Test
	void reusesExistingArticleAndLinkByUrl() throws Exception {
		Attraction attraction = attractions.save(attraction("곤지암도자공원"));
		saved.add(attraction);
		Article existing = articles.save(Article.create(URL, "이전 제목", null, null));
		links.save(AttractionArticle.create(attraction, existing));
		given(client.listCotIds()).willReturn(List.of(COT_ID));
		given(client.fetch(COT_ID)).willReturn(source());

		runJob();

		Article article = articles.findByCotId(COT_ID).orElseThrow();
		assertThat(article.getId()).isEqualTo(existing.getId());
		assertThat(article.getTitle()).isEqualTo(source().title());
		assertThat(links.findAllByAttractionId(attraction.getId())).hasSize(1);
	}

	@Test
	void skipsShortNamesAndUnmentionedAttractions() throws Exception {
		Attraction shortName = attractions.save(attraction("광주"));
		Attraction unmentioned = attractions.save(attraction("경복궁"));
		saved.addAll(List.of(shortName, unmentioned));
		given(client.listCotIds()).willReturn(List.of(COT_ID));
		given(client.fetch(COT_ID)).willReturn(source());

		runJob();

		assertThat(articles.findByCotId(COT_ID)).isPresent();
		assertThat(links.findAllByAttractionId(shortName.getId())).isEmpty();
		assertThat(links.findAllByAttractionId(unmentioned.getId())).isEmpty();
	}

	@Test
	void doesNotLinkPlacesWithTheSameName() throws Exception {
		Attraction first = attractions.save(attraction("곤지암도자공원"));
		Attraction second = attractions.save(attraction("곤지암도자공원"));
		saved.addAll(List.of(first, second));
		given(client.listCotIds()).willReturn(List.of(COT_ID));
		given(client.fetch(COT_ID)).willReturn(source());

		runJob();

		assertThat(articles.findByCotId(COT_ID)).isPresent();
		assertThat(links.findAllByAttractionId(first.getId())).isEmpty();
		assertThat(links.findAllByAttractionId(second.getId())).isEmpty();
	}

	private void runJob() throws Exception {
		var parameters = new JobParametersBuilder()
			.addString("runId", UUID.randomUUID().toString()).toJobParameters();
		assertThat(jobOperator.start(attractionArticleJob, parameters).getStatus())
			.isEqualTo(BatchStatus.COMPLETED);
	}

	private TravelArticle source() {
		return new TravelArticle(COT_ID, URL, "광주 여행",
			LocalDateTime.of(2017, 5, 22, 12, 57, 27), List.of("곤지암도자공원", "영은미술관"));
	}

	private Attraction attraction(String name) {
		return Attraction.create(null, name, null, null, AttractionType.TOURIST_SPOT,
			new Coordinate(37.5, 127.0), "경기도 광주", new OperatingInfo(null, null, null, null));
	}
}
