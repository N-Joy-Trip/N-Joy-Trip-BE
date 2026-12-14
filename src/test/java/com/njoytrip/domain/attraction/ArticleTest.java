package com.njoytrip.domain.attraction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;

import com.njoytrip.domain.common.Image;

class ArticleTest {

	@Test
	void create() {
		Article article = AttractionFixture.article();

		assertThat(article.getUrl()).isEqualTo("https://example.com/article");
		assertThat(article.getTitle()).isEqualTo("기사");
		assertThat(article.getImage().url()).isEqualTo("https://example.com/article.jpg");
		assertThat(article.getPublishedAt()).isEqualTo(LocalDateTime.of(2026, 12, 14, 12, 0));
	}

	@Test
	void update() {
		Article article = AttractionFixture.article();
		Image image = new Image("https://example.com/new.jpg");
		LocalDateTime publishedAt = LocalDateTime.of(2026, 12, 15, 9, 0);

		article.update(" 새 기사 ", image, publishedAt);

		assertThat(article.getUrl()).isEqualTo("https://example.com/article");
		assertThat(article.getTitle()).isEqualTo("새 기사");
		assertThat(article.getImage()).isEqualTo(image);
		assertThat(article.getPublishedAt()).isEqualTo(publishedAt);
	}

	@Test
	void requiresUrlAndTitle() {
		assertThatThrownBy(() -> Article.create(null, "제목", null, null))
			.isInstanceOf(NullPointerException.class);
		assertThatThrownBy(() -> Article.create("https://example.com", null, null, null))
			.isInstanceOf(NullPointerException.class);
		assertThatThrownBy(() -> AttractionFixture.article().update(null, null, null))
			.isInstanceOf(NullPointerException.class);
	}
}
