package com.njoytrip.domain.attraction;

import static java.util.Objects.requireNonNull;

import com.njoytrip.domain.BaseEntity;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@Table(
	name = "attraction_article",
	uniqueConstraints = @UniqueConstraint(
		name = "uk_attraction_article_pair", columnNames = {"attraction_id", "article_id"}
	),
	indexes = @Index(name = "idx_attraction_article_article", columnList = "article_id")
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AttractionArticle extends BaseEntity {

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "attraction_id", nullable = false)
	private Attraction attraction;

	@ManyToOne(fetch = FetchType.LAZY, optional = false)
	@JoinColumn(name = "article_id", nullable = false)
	private Article article;

	public static AttractionArticle create(Attraction attraction, Article article) {
		AttractionArticle attractionArticle = new AttractionArticle();
		attractionArticle.attraction = requireNonNull(attraction);
		attractionArticle.article = requireNonNull(article);
		return attractionArticle;
	}
}
