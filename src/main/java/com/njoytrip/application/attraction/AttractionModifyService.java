package com.njoytrip.application.attraction;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.njoytrip.application.attraction.provider.AttractionRegister;
import com.njoytrip.application.attraction.required.ArticleRepository;
import com.njoytrip.application.attraction.required.AttractionArticleRepository;
import com.njoytrip.application.attraction.required.AttractionRepository;
import com.njoytrip.application.common.BusinessException;
import com.njoytrip.domain.attraction.Article;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.AttractionArticle;

import lombok.RequiredArgsConstructor;

@Service
@Transactional
@RequiredArgsConstructor
public class AttractionModifyService implements AttractionRegister {
	private final AttractionRepository attractionRepository;
	private final ArticleRepository articleRepository;
	private final AttractionArticleRepository attractionArticleRepository;
	private final ApplicationEventPublisher events;

	@Override
	public Attraction create(Attraction attraction, List<Article> articles) {
		validateType(attraction);
		validateContentId(attraction.getContentId());
		Attraction savedAttraction = attractionRepository.save(attraction);
		saveArticles(savedAttraction, articles);
		events.publishEvent(new AttractionSearchChanged(savedAttraction.getId()));
		return savedAttraction;
	}

	@Override
	public Attraction update(Long attractionId, Attraction changes, List<Article> articles) {
		Attraction attraction = attractionRepository.findById(attractionId)
			.orElseThrow(() -> new BusinessException(AttractionErrorCode.ATTRACTION_NOT_FOUND));

		validateType(changes);
		attraction.updateInfo(changes.getName(), changes.getDescription(), changes.getImage(),
			changes.getType(), changes.getCoordinate(), changes.getAddress(), changes.getOperatingInfo());

		attractionArticleRepository.deleteAllByAttractionId(attractionId);
		saveArticles(attraction, articles);
		events.publishEvent(new AttractionSearchChanged(attractionId));
		return attraction;
	}

	@Override
	public void delete(Long attractionId) {
		Attraction attraction = attractionRepository.findById(attractionId)
			.orElseThrow(() -> new BusinessException(AttractionErrorCode.ATTRACTION_NOT_FOUND));
		attractionArticleRepository.deleteAllByAttractionId(attractionId);
		attractionRepository.delete(attraction);
		events.publishEvent(new AttractionSearchChanged(attractionId));
	}

	private void saveArticles(Attraction attraction, List<Article> articles) {
		Set<String> urls = new HashSet<>();
		for (Article article : articles) {
			if (!urls.add(article.getUrl())) {
				continue;
			}
			Article savedArticle = articleRepository.findByUrl(article.getUrl())
				.orElseGet(() -> articleRepository.save(article));
			savedArticle.update(article.getTitle(), article.getImage(), article.getPublishedAt());
			attractionArticleRepository.save(AttractionArticle.create(attraction, savedArticle));
		}
	}

	private void validateType(Attraction attraction) {
		if (!attraction.getType().isSupported()) {
			throw new BusinessException(AttractionErrorCode.ATTRACTION_TYPE_UNSUPPORTED);
		}
	}

	private void validateContentId(String contentId) {
		if (contentId != null && attractionRepository.findByContentId(contentId).isPresent()) {
			throw new BusinessException(AttractionErrorCode.ATTRACTION_CONTENT_ID_BAD_REQUEST);
		}
	}
}
