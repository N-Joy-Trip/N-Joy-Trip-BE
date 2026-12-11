package com.njoytrip.domain.shared;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import com.njoytrip.domain.common.DomainException;
import com.njoytrip.domain.common.Image;

class ImageTest {
	@Test
	void createWithoutUrl() {
		assertThat(new Image(null).url()).isNull();
	}

	@ParameterizedTest
	@ValueSource(strings = {
		"http://example.com/photo.jpg",
		"https://cdn.example.com/my-photo.webp",
		"https://cdn.example.com/photo.jpg?w=300&quality=80",
		"https://example.com?id=123",
		"HTTPS://CDN.EXAMPLE.COM/MyPhoto.jpg"
	})
	void create(String url) {
		Image image = new Image(url);
		assertThat(image.url()).isEqualTo(url);
	}

	@ParameterizedTest
	@EmptySource
	@ValueSource(strings = {
		"cdn.example.com/photo.jpg",
		"/images/photo.jpg",
		"ftp://example.com/photo.jpg",
		"https:///photo.jpg",
		"https://-cdn.example.com/photo.jpg",
		"https://example.com/my photo.jpg",
		"https://example.com/photo.jpg?w=3\t00",
		"https://example.com/photo.jpg?w=3\n00"
	})
	void createFail(String url) {
		assertThatThrownBy(() -> new Image(url))
			.isInstanceOf(DomainException.class);
	}
}
