package com.njoytrip.domain.common;

import java.util.regex.Pattern;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;

@Embeddable
public record Image(@Column(length = 2048) String url) {
	private static final Pattern PATTERN = Pattern.compile(
		"https?://(?:localhost|[a-z0-9]+(?:-+[a-z0-9]+)*"
			+ "(?:\\.[a-z0-9]+(?:-+[a-z0-9]+)*)+)"
			+ "(?::[0-9]+)?"
			+ "(?:[/?#][^\\s\"'<>]*)?",
		Pattern.CASE_INSENSITIVE
	);

	public Image {
		if (url != null && !PATTERN.matcher(url).matches()) {
			throw new DomainException(CommonDomainErrorCode.IMAGE_URL_INVALID);
		}
	}
}
