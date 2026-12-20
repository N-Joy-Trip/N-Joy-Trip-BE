package com.njoytrip.application.attraction.provider;

import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.Article;
import com.njoytrip.domain.attraction.enums.AttractionType;
import com.njoytrip.application.attraction.AttractionDetails;
import com.njoytrip.application.attraction.AttractionSlice;

import java.util.List;

public interface AttractionFinder {

	Attraction findById(Long attractionId);

	AttractionDetails findDetails(Attraction attraction);

	AttractionSlice search(String name, AttractionType type, Long cursor, int size);

	List<Article> findArticles(Long attractionId);

}
