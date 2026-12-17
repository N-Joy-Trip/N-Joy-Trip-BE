package com.njoytrip.application.attraction.provider;

import java.util.List;

import com.njoytrip.domain.attraction.Article;
import com.njoytrip.domain.attraction.Attraction;

public interface AttractionRegister {
	Attraction create(Attraction attraction, List<Article> articles);

	Attraction update(Long attractionId, Attraction changes, List<Article> articles);

	void delete(Long attractionId);
}
