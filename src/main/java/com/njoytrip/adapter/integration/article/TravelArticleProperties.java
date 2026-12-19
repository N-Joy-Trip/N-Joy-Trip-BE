package com.njoytrip.adapter.integration.article;

import java.net.URI;
import java.time.Duration;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("attraction.article.source")
public record TravelArticleProperties(
	URI sitemapUrl,
	URI detailUrl,
	URI articleUrl,
	String detailCommand,
	String detailTypeId,
	Duration connectTimeout,
	Duration readTimeout
) {
}
