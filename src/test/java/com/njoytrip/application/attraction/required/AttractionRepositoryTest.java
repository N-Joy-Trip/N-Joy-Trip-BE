package com.njoytrip.application.attraction.required;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;

import com.njoytrip.NJoyTripTestConfiguration;
import com.njoytrip.domain.attraction.Article;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.AttractionArticle;
import com.njoytrip.domain.attraction.Coordinate;
import com.njoytrip.domain.attraction.OperatingInfo;
import com.njoytrip.domain.attraction.enums.AttractionType;

import jakarta.persistence.EntityManager;

@SpringBootTest
@Transactional
@Import(NJoyTripTestConfiguration.class)
class AttractionRepositoryTest {

	@Autowired
	AttractionRepository attractions;

	@Autowired
	ArticleRepository articles;

	@Autowired
	AttractionArticleRepository links;

	@Autowired
	EntityManager entityManager;

	@Test
	void searchesWithOptionalFilters() {
		attractions.save(attraction("서울 관광지"));
		attractions.save(attraction("부산 관광지"));
		entityManager.flush();

		assertThat(attractions.search(null, null, null, PageRequest.of(0, 10))).hasSize(2);
		assertThat(attractions.search("서울", AttractionType.TOURIST_SPOT, null, PageRequest.of(0, 10)))
			.extracting(Attraction::getName).containsExactly("서울 관광지");
	}

	@Test
	void hidesFestivalsFromDiscoveryAndDetailSync() {
		attractions.save(attraction("서울 관광지"));
		var festival = attractions.save(Attraction.create("12345", "서울 축제", null, null, AttractionType.FESTIVAL,
			new Coordinate(37.5, 127.0), "서울", new OperatingInfo(null, null, null, null)));
		entityManager.flush();

		assertThat(attractions.search(null, null, null, PageRequest.of(0, 10)))
			.extracting(Attraction::getName).containsExactly("서울 관광지");
		assertThat(attractions.search(null, AttractionType.FESTIVAL, null, PageRequest.of(0, 10))).isEmpty();
		assertThat(attractions.findPendingDetails(PageRequest.of(0, 10))).isEmpty();
		assertThat(attractions.findById(festival.getId())).isPresent();
	}

	@Test
	void deletesOnlyLinksForRequestedAttraction() {
		Attraction first = attractions.save(attraction("첫 관광지"));
		Attraction second = attractions.save(attraction("둘째 관광지"));
		Article article = articles.save(Article.create("https://example.com/news", "기사", null, null));
		links.save(AttractionArticle.create(first, article));
		links.save(AttractionArticle.create(second, article));
		entityManager.flush();
		entityManager.clear();

		assertThat(links.findAllByAttractionId(first.getId())).hasSize(1);
		links.deleteAllByAttractionId(first.getId());
		entityManager.flush();
		entityManager.clear();

		assertThat(links.findAllByAttractionId(first.getId())).isEmpty();
		assertThat(links.findAllByAttractionId(second.getId())).hasSize(1);
		assertThat(articles.findByUrl(article.getUrl())).isPresent();
	}

	private Attraction attraction(String name) {
		return Attraction.create(null, name, null, null, AttractionType.TOURIST_SPOT,
			new Coordinate(37.5, 127.0), "서울", new OperatingInfo(null, null, null, null));
	}
}
