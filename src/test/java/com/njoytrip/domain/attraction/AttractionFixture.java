package com.njoytrip.domain.attraction;

import java.time.LocalDateTime;

import com.njoytrip.domain.attraction.enums.AttractionType;
import com.njoytrip.domain.common.Image;

final class AttractionFixture {

	private AttractionFixture() {
	}

	static Attraction attraction() {
		return Attraction.create("123", " 관광지 ", "설명", new Image("https://example.com/place.jpg"),
			AttractionType.TOURIST_SPOT, coordinate(), "서울 종로구", operatingInfo());
	}

	static Article article() {
		return Article.create("https://example.com/article", " 기사 ",
			new Image("https://example.com/article.jpg"), LocalDateTime.of(2026, 12, 14, 12, 0));
	}

	static Coordinate coordinate() {
		return new Coordinate(37.5, 127.0);
	}

	static OperatingInfo operatingInfo() {
		return new OperatingInfo("02-123-4567", "09:00~18:00", "월요일", true);
	}
}
