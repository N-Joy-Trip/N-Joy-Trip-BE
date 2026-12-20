package com.njoytrip.application.attraction;

import java.util.List;

import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.njoytrip.application.attraction.provider.AttractionFinder;
import com.njoytrip.application.attraction.required.AttractionArticleRepository;
import com.njoytrip.application.attraction.required.AttractionRepository;
import com.njoytrip.application.common.BusinessException;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.Article;
import com.njoytrip.domain.attraction.AttractionArticle;
import com.njoytrip.domain.attraction.enums.AttractionType;

import lombok.RequiredArgsConstructor;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class AttractionQueryService implements AttractionFinder {

	private final AttractionRepository attractionRepository;
	private final AttractionArticleRepository attractionArticleRepository;

	@Override
	public Attraction findById(Long attractionId) {
		return attractionRepository.findById(attractionId).orElseThrow(() ->
			new BusinessException(AttractionErrorCode.ATTRACTION_NOT_FOUND));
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
