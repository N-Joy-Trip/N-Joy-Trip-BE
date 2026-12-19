package com.njoytrip.domain.attraction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class AttractionArticleTest {

	@Test
	void create() {
		Attraction attraction = AttractionFixture.attraction();
		Article article = AttractionFixture.article();

		AttractionArticle link = AttractionArticle.create(attraction, article);

		assertThat(link.getAttraction()).isSameAs(attraction);
		assertThat(link.getArticle()).isSameAs(article);
	}

	@Test
	void requiresBothSides() {
		assertThatThrownBy(() -> AttractionArticle.create(null, AttractionFixture.article()))
			.isInstanceOf(NullPointerException.class);
		assertThatThrownBy(() -> AttractionArticle.create(AttractionFixture.attraction(), null))
			.isInstanceOf(NullPointerException.class);
	}
}
