package com.njoytrip.domain.attraction;

import static java.util.Objects.*;

import java.time.LocalDateTime;

import com.njoytrip.domain.BaseEntity;
import com.njoytrip.domain.common.Image;

import jakarta.persistence.AttributeOverride;
import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Entity
@Getter
@Table(name = "article",
	uniqueConstraints = {
		@UniqueConstraint(name = "uk_article_url", columnNames = "url"),
		@UniqueConstraint(name = "uk_article_cot_id", columnNames = "cot_id")
	}
)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Article extends BaseEntity {

	@Column(name = "cot_id", length = 36)
	private String cotId;

	@Column(nullable = false, length = 512)
	private String url;

	@Column(nullable = false, length = 300)
	private String title;

	@Embedded
	@AttributeOverride(name = "url", column = @Column(name = "image_url", length = 2048))
	private Image image;

	private LocalDateTime publishedAt;

	public static Article create(String url, String title, Image image, LocalDateTime publishedAt) {
		Article article = new Article();
		article.url = requireNonNull(url).strip();
		article.update(title, image, publishedAt);
		return article;
	}

	public void update(String title, Image image, LocalDateTime publishedAt) {
		this.title = requireNonNull(title).strip();
		this.image = image;
		this.publishedAt = publishedAt;
	}

	public void updateFromSource(String cotId, String title, Image sourceImage, LocalDateTime publishedAt) {
		this.cotId = requireNonNull(cotId);
		if (image == null && sourceImage != null) {
			image = sourceImage;
		}
		update(title, image, publishedAt);
	}
}
