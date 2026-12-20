package com.njoytrip.application.attraction;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.PageRequest;

import java.util.List;

import com.njoytrip.application.attraction.provider.AttractionFinder;
import com.njoytrip.application.attraction.required.AttractionDetailsSource;
import com.njoytrip.application.attraction.required.AttractionRepository;
import com.njoytrip.application.common.BusinessException;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.Article;
import com.njoytrip.domain.attraction.AttractionArticle;
import com.njoytrip.domain.attraction.OperatingInfo;
import com.njoytrip.domain.attraction.enums.AttractionType;
import com.njoytrip.application.attraction.required.AttractionArticleRepository;

import lombok.RequiredArgsConstructor;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class AttractionQueryService implements AttractionFinder {

	private final AttractionRepository attractionRepository;
	private final AttractionArticleRepository attractionArticleRepository;
	private final AttractionDetailsSource attractionDetailsSource;

	@Override
	public Attraction findById(Long attractionId) {
		return attractionRepository.findById(attractionId).orElseThrow(() ->
			new BusinessException(AttractionErrorCode.ATTRACTION_NOT_FOUND));
	}

	@Override
	@Transactional(propagation = Propagation.NOT_SUPPORTED)
	public AttractionDetails findDetails(Attraction attraction) {
		String description = attraction.getDescription();
		OperatingInfo operatingInfo = attraction.getOperatingInfo();
		String contentId = attraction.getContentId();
		if (contentId == null || !contentId.matches("[0-9]+")) {
			return new AttractionDetails(description, operatingInfo);
		}
		if (description == null || description.isBlank()) {
			description = attractionDetailsSource.findOverview(contentId).orElse(description);
		}
		var type = attraction.getType();
		if (operatingInfo == null || missing(operatingInfo.phoneNumber()) || missing(operatingInfo.operatingHours())
			|| missing(operatingInfo.closedDays()) || operatingInfo.parkingAvailable() == null
			|| type == AttractionType.FESTIVAL || type == AttractionType.LEISURE_SPORTS) {
			var external = attractionDetailsSource.findOperatingInfo(contentId, type);
			if (external.isPresent()) {
				var details = external.get();
				return new AttractionDetails(description, merge(operatingInfo, details.info()), details.facts());
			}
		}
		return new AttractionDetails(description, operatingInfo);
	}

	private OperatingInfo merge(OperatingInfo stored, OperatingInfo external) {
		if (stored == null) {
			return external;
		}
		return new OperatingInfo(
			prefer(stored.phoneNumber(), external.phoneNumber()),
			prefer(stored.operatingHours(), external.operatingHours()),
			prefer(stored.closedDays(), external.closedDays()),
			stored.parkingAvailable() == null ? external.parkingAvailable() : stored.parkingAvailable());
	}

	private String prefer(String stored, String external) {
		if (missing(stored)) {
			return external;
		}
		return stored;
	}

	private boolean missing(String value) {
		return value == null || value.isBlank();
	}

	@Override
	public AttractionSlice search(String name, AttractionType type, Long cursor, int size) {
		List<Attraction> results = attractionRepository.search(name, type, cursor, PageRequest.of(0, size + 1));
		boolean hasNext = results.size() > size;
		List<Attraction> content = results.subList(0, Math.min(size, results.size()));
		Long nextCursor = hasNext ? content.getLast().getId() : null;
		return new AttractionSlice(content, nextCursor, hasNext);
	}

	@Override
	public List<Article> findArticles(Long attractionId) {
		return attractionArticleRepository.findAllByAttractionId(attractionId).stream()
			.map(AttractionArticle::getArticle).toList();
	}

}
