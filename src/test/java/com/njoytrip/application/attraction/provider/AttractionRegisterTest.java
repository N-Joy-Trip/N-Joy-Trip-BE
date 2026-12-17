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
import com.njoytrip.application.attraction.required.ArticleRepository;
import com.njoytrip.application.attraction.required.AttractionRepository;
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
class AttractionRegisterTest {

	@Autowired
	AttractionRegister service;

	@Autowired
	AttractionRepository attractions;


	@Autowired
	ArticleRepository articles;

	@Autowired
	EntityManager entityManager;

	@Test
	void create() {
		Article existing = articles.save(article("shared"));
		service.create(attraction("123", "관광지"),
			List.of(article("shared"), article("new"), article("new")));
		entityManager.flush();
		entityManager.clear();

		Attraction saved = attractions.findByContentId("123").orElseThrow();
		Long linkCount = entityManager.createQuery("""
			select count(link) from AttractionArticle link where link.attraction.id = :attractionId
			""", Long.class).setParameter("attractionId", saved.getId()).getSingleResult();
		assertThat(linkCount).isEqualTo(2);
		assertThat(articles.findByUrl(existing.getUrl()).orElseThrow().getId()).isEqualTo(existing.getId());
	}

	@Test
	void duplicateContentId() {
		service.create(attraction("123", "첫 관광지"), List.of());

		assertThatThrownBy(() -> service.create(attraction("123", "둘째 관광지"), List.of()))
			.isInstanceOfSatisfying(BusinessException.class, exception ->
				assertThat(exception.getErrorCode())
					.isEqualTo(AttractionErrorCode.ATTRACTION_CONTENT_ID_BAD_REQUEST));
	}

	@Test
	void update() {
		service.create(attraction("123", "기존 관광지"), List.of(article("keep"), article("remove")));
		entityManager.flush();
		entityManager.clear();
		Long attractionId = attractions.findByContentId("123").orElseThrow().getId();

		Attraction changes = attraction(null, "수정한 관광지");
		service.update(attractionId, changes, List.of(article("keep"), article("add")));
		entityManager.flush();
		entityManager.clear();

		Attraction updated = attractions.findById(attractionId).orElseThrow();
		assertThat(updated.getName()).isEqualTo("수정한 관광지");
		assertThat(updated.getContentId()).isEqualTo("123");
		assertThat(entityManager.createQuery("""
			select link.article.url from AttractionArticle link where link.attraction.id = :attractionId
			""", String.class).setParameter("attractionId", attractionId).getResultList())
			.containsExactlyInAnyOrder("https://example.com/keep", "https://example.com/add");
		assertThat(articles.findByUrl("https://example.com/remove")).isPresent();
	}

	@Test
	void delete() {
		service.create(attraction("123", "삭제할 관광지"), List.of(article("shared")));
		service.create(attraction("456", "남길 관광지"), List.of(article("shared")));
		entityManager.flush();
		entityManager.clear();
		Long attractionId = attractions.findByContentId("123").orElseThrow().getId();

		service.delete(attractionId);
		entityManager.flush();
		entityManager.clear();

		assertThat(attractions.findById(attractionId)).isEmpty();
		assertThat(attractions.findByContentId("456")).isPresent();
		assertThat(articles.findByUrl("https://example.com/shared")).isPresent();
	}

	@Test
	void deleteMissingAttraction() {
		assertThatThrownBy(() -> service.delete(Long.MAX_VALUE))
			.isInstanceOfSatisfying(BusinessException.class, exception ->
				assertThat(exception.getErrorCode()).isEqualTo(AttractionErrorCode.ATTRACTION_NOT_FOUND));
	}


	private Article article(String path) {
		return Article.create("https://example.com/" + path, "기사", null, null);
	}

	private Attraction attraction(String contentId, String name) {
		return Attraction.create(contentId, name, "설명", null, AttractionType.TOURIST_SPOT,
			new Coordinate(37.5, 127.0), "서울", new OperatingInfo(null, null, null, false));
	}
}
