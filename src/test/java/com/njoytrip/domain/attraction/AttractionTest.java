package com.njoytrip.domain.attraction;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

import com.njoytrip.domain.attraction.enums.AttractionType;
import com.njoytrip.domain.common.Image;

class AttractionTest {

	@Test
	void create() {
		Attraction attraction = AttractionFixture.attraction();

		assertThat(attraction.getContentId()).isEqualTo("123");
		assertThat(attraction.getName()).isEqualTo("관광지");
		assertThat(attraction.getDescription()).isEqualTo("설명");
		assertThat(attraction.getImage().url()).isEqualTo("https://example.com/place.jpg");
		assertThat(attraction.getType()).isEqualTo(AttractionType.TOURIST_SPOT);
		assertThat(attraction.getCoordinate()).isEqualTo(AttractionFixture.coordinate());
		assertThat(attraction.getAddress()).isEqualTo("서울 종로구");
		assertThat(attraction.getOperatingInfo()).isEqualTo(AttractionFixture.operatingInfo());
	}

	@Test
	void updateInfo() {
		Attraction attraction = AttractionFixture.attraction();
		Image image = new Image("https://example.com/new.jpg");
		Coordinate coordinate = new Coordinate(35.0, 129.0);
		OperatingInfo operatingInfo = new OperatingInfo(null, null, null, false);

		attraction.updateInfo(" 새 이름 ", "새 설명", image, AttractionType.RESTAURANT,
			coordinate, "부산 해운대구", operatingInfo);

		assertThat(attraction.getContentId()).isEqualTo("123");
		assertThat(attraction.getName()).isEqualTo("새 이름");
		assertThat(attraction.getDescription()).isEqualTo("새 설명");
		assertThat(attraction.getImage()).isEqualTo(image);
		assertThat(attraction.getType()).isEqualTo(AttractionType.RESTAURANT);
		assertThat(attraction.getCoordinate()).isEqualTo(coordinate);
		assertThat(attraction.getAddress()).isEqualTo("부산 해운대구");
		assertThat(attraction.getOperatingInfo()).isEqualTo(operatingInfo);
	}

	@Test
	void requiresCoreFields() {
		Attraction attraction = AttractionFixture.attraction();
		Coordinate coordinate = AttractionFixture.coordinate();
		OperatingInfo operatingInfo = AttractionFixture.operatingInfo();

		assertThatThrownBy(() -> attraction.updateInfo(null, null, null, AttractionType.TOURIST_SPOT,
			coordinate, "주소", operatingInfo)).isInstanceOf(NullPointerException.class);
		assertThatThrownBy(() -> attraction.updateInfo("이름", null, null, null,
			coordinate, "주소", operatingInfo)).isInstanceOf(NullPointerException.class);
		assertThatThrownBy(() -> attraction.updateInfo("이름", null, null, AttractionType.TOURIST_SPOT,
			null, "주소", operatingInfo)).isInstanceOf(NullPointerException.class);
		assertThatThrownBy(() -> attraction.updateInfo("이름", null, null, AttractionType.TOURIST_SPOT,
			coordinate, null, operatingInfo)).isInstanceOf(NullPointerException.class);
		assertThatThrownBy(() -> attraction.updateInfo("이름", null, null, AttractionType.TOURIST_SPOT,
			coordinate, "주소", null)).isInstanceOf(NullPointerException.class);
	}
}
