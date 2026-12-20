package com.njoytrip.adapter.integration.batch.attraction;

import java.util.Arrays;

import org.springframework.batch.infrastructure.item.ItemProcessor;
import org.springframework.stereotype.Component;

import com.njoytrip.adapter.integration.batch.attraction.AttractionApiClient.TourAttraction;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.Coordinate;
import com.njoytrip.domain.attraction.OperatingInfo;
import com.njoytrip.domain.common.DomainException;
import com.njoytrip.domain.common.Image;

import lombok.extern.slf4j.Slf4j;

@Slf4j
@Component
class AttractionSyncProcessor implements ItemProcessor<TourAttraction, Attraction> {

	@Override
	public Attraction process(TourAttraction source) {
		if (source.title() == null || source.title().isBlank() || source.addr1() == null || source.addr1().isBlank()
			|| source.mapy() == null || source.mapx() == null) {
			log.warn("필수 정보가 없는 관광지 제외 contentId={}", source.contentid());
			return null;
		}

		Coordinate coordinate;
		try {
			coordinate = new Coordinate(source.mapy(), source.mapx());
		} catch (DomainException exception) {
			log.warn("유효하지 않은 좌표를 가진 관광지 제외 contentId={}", source.contentid());
			return null;
		}
		var type = Arrays.stream(TourContentType.values())
			.filter(candidate -> Integer.valueOf(candidate.getId()).equals(source.contenttypeid()))
			.findFirst();
		if (type.isEmpty()) {
			log.warn("지원하지 않는 장소 유형 제외 contentId={} contentTypeId={}", source.contentid(), source.contenttypeid());
			return null;
		}
		return Attraction.create(source.contentid(), source.title(), null, image(source), type.get().getAttractionType(),
			coordinate, source.addr1().strip(), new OperatingInfo(null, null, null, null));
	}

	private static Image image(TourAttraction source) {
		if (source.firstimage() == null || source.firstimage().isBlank()) {
			return null;
		}
		try {
			return new Image(source.firstimage());
		} catch (DomainException exception) {
			log.warn("유효하지 않은 관광지 이미지 제외 contentId={}", source.contentid());
			return null;
		}
	}
}
