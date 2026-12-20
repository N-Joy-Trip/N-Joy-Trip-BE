package com.njoytrip.adapter.integration.batch.attraction;

import static java.util.function.Function.identity;
import static java.util.stream.Collectors.toMap;

import org.springframework.batch.infrastructure.item.Chunk;
import org.springframework.batch.infrastructure.item.ItemWriter;
import org.springframework.stereotype.Component;

import com.njoytrip.application.attraction.required.AttractionRepository;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.OperatingInfo;
import com.njoytrip.domain.common.Image;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
class AttractionSyncWriter implements ItemWriter<Attraction> {

	private final AttractionRepository attractionRepository;

	@Override
	public void write(Chunk<? extends Attraction> chunk) {
		var contentIds = chunk.getItems().stream().map(Attraction::getContentId).toList();
		var existing = attractionRepository.findByContentIdIn(contentIds).stream()
			.collect(toMap(Attraction::getContentId, identity()));

		for (Attraction source : chunk) {
			Attraction attraction = existing.get(source.getContentId());
			if (attraction == null) {
				attractionRepository.save(source);
				continue;
			}
			update(attraction, source);
		}
	}

	private void update(Attraction attraction, Attraction source) {
		Image image = attraction.getImage();
		if (source.getImage() != null) {
			image = source.getImage();
		}
		OperatingInfo operatingInfo = attraction.getOperatingInfo();
		if (operatingInfo == null) {
			operatingInfo = source.getOperatingInfo();
		}
		attraction.updateInfo(source.getName(), attraction.getDescription(), image, source.getType(),
			source.getCoordinate(), source.getAddress(), operatingInfo);
	}
}
