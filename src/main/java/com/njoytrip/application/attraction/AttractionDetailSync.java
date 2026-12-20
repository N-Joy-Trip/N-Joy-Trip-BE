package com.njoytrip.application.attraction;

import java.time.Instant;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import com.njoytrip.application.attraction.required.AttractionDetailsSource;
import com.njoytrip.application.attraction.required.AttractionRepository;
import com.njoytrip.domain.attraction.Attraction;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AttractionDetailSync {

	private final AttractionDetailsSource source;
	private final AttractionRepository attractions;
	private final ApplicationEventPublisher events;
	private final TransactionTemplate transaction;

	public void sync(Attraction attraction) {
		String overview = findOverview(attraction);
		var operatingInfo = source.findOperatingInfo(attraction.getContentId(), attraction.getType()).orElse(null);

		transaction.executeWithoutResult(status -> attractions.findForDetailsUpdate(attraction.getId())
			.filter(current -> current.getDetailsSyncedAt() == null && current.getType() == attraction.getType())
			.ifPresent(current -> {
				if (current.syncDetails(overview, operatingInfo, Instant.now())) {
					events.publishEvent(new AttractionSearchChanged(current.getId()));
				}
			}));
	}

	private String findOverview(Attraction attraction) {
		if (attraction.needsOverview()) {
			return source.findOverview(attraction.getContentId()).orElse(null);
		}
		return null;
	}
}
