package com.njoytrip.adapter.integration.article;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.batch.infrastructure.item.Chunk;
import org.springframework.batch.infrastructure.item.ItemWriter;

import com.njoytrip.application.attraction.required.ArticleRepository;
import com.njoytrip.application.attraction.required.AttractionArticleRepository;
import com.njoytrip.application.attraction.required.AttractionRepository;
import com.njoytrip.domain.attraction.Article;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.AttractionArticle;

public class AttractionArticleWriter implements ItemWriter<TravelArticle> {

	private final ArticleRepository articles;
	private final AttractionArticleRepository links;
	private final Map<String, List<Attraction>> attractionsByName;

	public AttractionArticleWriter(ArticleRepository articles, AttractionArticleRepository links,
		AttractionRepository attractions) {
		this.articles = articles;
		this.links = links;
		this.attractionsByName = attractions.findAll().stream()
			.filter(attraction -> attraction.getName() != null)
			.collect(Collectors.groupingBy(attraction -> compact(attraction.getName())));
	}

	@Override
	public void write(Chunk<? extends TravelArticle> chunk) {
		for (TravelArticle source : chunk) {
			Article article = articles.findByCotId(source.cotId())
				.or(() -> articles.findByUrl(source.url()))
				.orElseGet(() -> Article.create(source.url(), source.title(), null, source.publishedAt()));
			article.updateFromSource(source.cotId(), source.title(), source.publishedAt());
			article = articles.save(article);

			String mentioned = compact(source.title() + " " + String.join(" ", source.placeHeadings()));
			for (var entry : attractionsByName.entrySet()) {
				if (entry.getKey().length() < 3 || entry.getValue().size() != 1
					|| !mentioned.contains(entry.getKey())) {
					continue;
				}
				Attraction attraction = entry.getValue().getFirst();
				if (!links.existsByAttractionIdAndArticleId(attraction.getId(), article.getId())) {
					links.save(AttractionArticle.create(attraction, article));
				}
			}
		}
	}

	private static String compact(String value) {
		return value.replaceAll("\\s+", "");
	}
}
