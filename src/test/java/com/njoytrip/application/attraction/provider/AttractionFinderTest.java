package com.njoytrip.application.attraction.provider;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

import com.njoytrip.NJoyTripTestConfiguration;
import com.njoytrip.application.attraction.AttractionErrorCode;
import com.njoytrip.application.common.BusinessException;
import com.njoytrip.domain.attraction.Article;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.Coordinate;
import com.njoytrip.domain.attraction.OperatingInfo;
import com.njoytrip.domain.attraction.enums.AttractionType;

import jakarta.persistence.EntityManager;

@SpringBootTest
@Transactional
@Import(NJoyTripTestConfiguration.class)
class AttractionFinderTest {

	@Autowired
	AttractionFinder finder;

	@Autowired
	AttractionRegister register;

	@Autowired
	EntityManager entityManager;

	@Test
	void findsAttractionAndArticles() {
		Attraction saved = register.create(attraction("서울 관광지"), List.of(
			article("one"), article("two")));
		entityManager.flush();
		entityManager.clear();

		assertThat(finder.findById(saved.getId()).getName()).isEqualTo("서울 관광지");
		assertThat(finder.findArticles(saved.getId())).extracting(Article::getUrl)
			.containsExactlyInAnyOrder("https://example.com/one", "https://example.com/two");
	}

	@Test
	void searchesAttractions() {
		register.create(attraction("서울 관광지"), List.of());
		register.create(attraction("부산 관광지"), List.of());
		entityManager.flush();

		assertThat(finder.search("서울", AttractionType.TOURIST_SPOT, null, 10)
			.content()).extracting(Attraction::getName).containsExactly("서울 관광지");
	}

	@Test
	void continuesFromCursor() {
		Attraction first = register.create(attraction("첫 관광지"), List.of());
		Attraction second = register.create(attraction("둘째 관광지"), List.of());
		entityManager.flush();

		var firstPage = finder.search(null, null, null, 1);
		assertThat(firstPage.content()).extracting(Attraction::getId).containsExactly(second.getId());
		assertThat(firstPage.hasNext()).isTrue();
		assertThat(firstPage.nextCursor()).isEqualTo(second.getId());

		var nextPage = finder.search(null, null, firstPage.nextCursor(), 1);
		assertThat(nextPage.content()).extracting(Attraction::getId).containsExactly(first.getId());
		assertThat(nextPage.hasNext()).isFalse();
		assertThat(nextPage.nextCursor()).isNull();
	}

	@Test
	void rejectsMissingAttraction() {
		assertThatThrownBy(() -> finder.findById(Long.MAX_VALUE))
			.isInstanceOfSatisfying(BusinessException.class, exception ->
				assertThat(exception.getErrorCode()).isEqualTo(AttractionErrorCode.ATTRACTION_NOT_FOUND));
	}

	private Attraction attraction(String name) {
		return Attraction.create(null, name, null, null, AttractionType.TOURIST_SPOT,
			new Coordinate(37.5, 127.0), "서울", new OperatingInfo(null, null, null, null));
	}

	private Article article(String path) {
		return Article.create("https://example.com/" + path, "기사", null, null);
	}
}
