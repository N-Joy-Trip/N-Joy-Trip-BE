package com.njoytrip.adapter.integration.batch.article;

import java.net.URI;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("attraction.article.source")
public record TravelArticleProperties(
	URI sitemapUrl,
	URI detailUrl,
	URI articleUrl,
	URI imageUrl,
	String detailCommand,
	String detailTypeId,
	Duration connectTimeout,
	Duration readTimeout
) {
}
