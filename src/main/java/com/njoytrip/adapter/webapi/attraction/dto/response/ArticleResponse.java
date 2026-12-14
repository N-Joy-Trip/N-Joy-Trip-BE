package com.njoytrip.adapter.webapi.attraction.dto.response;

import java.time.LocalDateTime;

public record ArticleResponse(String url, String title, String imageUrl, LocalDateTime publishedAt) {
}
