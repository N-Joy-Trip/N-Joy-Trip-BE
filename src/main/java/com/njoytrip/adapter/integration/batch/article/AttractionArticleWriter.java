package com.njoytrip.adapter.integration.batch.article;

import org.springframework.batch.infrastructure.item.Chunk;
import org.springframework.batch.infrastructure.item.ItemWriter;

import com.njoytrip.application.attraction.required.ArticleRepository;
import com.njoytrip.domain.attraction.Article;
import com.njoytrip.domain.common.Image;

import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
public class AttractionArticleWriter implements ItemWriter<TravelArticle> {

	private final ArticleRepository articles;
	private final AttractionArticleMatcher matcher;

	@Override
	public void write(Chunk<? extends TravelArticle> chunk) {
		for (TravelArticle source : chunk) {
			Article article = articles.findByCotId(source.cotId())
				.or(() -> articles.findByUrl(source.url()))
				.orElseGet(() -> Article.create(source.url(), source.title(), null, source.publishedAt()));
			Image sourceImage = null;
			if (source.imageUrl() != null) {
				sourceImage = new Image(source.imageUrl());
			}
			article.updateFromSource(source.cotId(), source.title(), sourceImage, source.publishedAt());
			article = articles.save(article);

			matcher.link(article, source.placeHeadings());
		}
	}
}
