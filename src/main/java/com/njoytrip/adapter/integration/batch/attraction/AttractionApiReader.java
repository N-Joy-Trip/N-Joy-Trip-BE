package com.njoytrip.adapter.integration.batch.attraction;

import java.util.Arrays;
import java.util.Collections;
import java.util.Iterator;

import org.springframework.batch.infrastructure.item.ExecutionContext;
import org.springframework.batch.infrastructure.item.ItemStreamReader;

import com.njoytrip.adapter.integration.batch.attraction.AttractionApiClient.TourAttraction;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RequiredArgsConstructor
class AttractionApiReader implements ItemStreamReader<TourAttraction> {

	private final AttractionApiClient attractionApiClient;
	private Iterator<TourAttraction> attractions = Collections.emptyIterator();
	private Iterator<TourContentType> types = Collections.emptyIterator();

	@Override
	public void open(ExecutionContext executionContext) {
		if (!attractionApiClient.isConfigured()) {
			log.info("TOUR_API_KEY 미설정으로 관광지 동기화를 건너뜁니다.");
			return;
		}
		types = Arrays.asList(TourContentType.values()).iterator();
	}

	@Override
	public TourAttraction read() {
		while (!attractions.hasNext() && types.hasNext()) {
			TourContentType type = types.next();
			var source = attractionApiClient.listAttractions(type);
			log.info("TourAPI 전국 장소 조회 유형={} 건수={}", type.getAttractionType(), source.size());
			attractions = source.values().iterator();
		}
		if (attractions.hasNext()) {
			return attractions.next();
		}
		return null;
	}
}
