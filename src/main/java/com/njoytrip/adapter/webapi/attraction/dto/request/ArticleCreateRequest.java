package com.njoytrip.adapter.webapi.attraction.dto.request;

import java.time.LocalDateTime;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ArticleCreateRequest(

	@NotBlank @Size(max = 512) String url,
	@NotBlank @Size(max = 300) String title,
	@Size(max = 2048) String imageUrl,
	LocalDateTime publishedAt
) {
}
