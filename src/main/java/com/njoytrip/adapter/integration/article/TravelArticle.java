package com.njoytrip.adapter.integration.article;

import java.time.LocalDateTime;
import java.util.List;

public record TravelArticle(String cotId, String url, String title,
	LocalDateTime publishedAt, List<String> placeHeadings) {
}
