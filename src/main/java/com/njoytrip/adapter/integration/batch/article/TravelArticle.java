package com.njoytrip.adapter.integration.batch.article;

import java.time.LocalDateTime;
import java.util.List;

public record TravelArticle(String cotId, String url, String title, String imageUrl,
	LocalDateTime publishedAt, List<String> placeHeadings) {
}
