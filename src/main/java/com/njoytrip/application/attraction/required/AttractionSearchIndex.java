package com.njoytrip.application.attraction.required;

import java.util.List;

import com.njoytrip.application.attraction.provider.AttractionCandidateFinder;
import com.njoytrip.application.attraction.provider.AttractionSearch.Criteria;
import com.njoytrip.application.attraction.provider.AttractionSearch.Page;
import com.njoytrip.application.attraction.provider.AttractionSearch.Result;
import com.njoytrip.domain.attraction.enums.AttractionType;

public interface AttractionSearchIndex {

	List<Long> findCandidateIds(AttractionCandidateFinder.Criteria criteria, int size);

	Page find(Criteria criteria);

	List<Result> suggest(String query, AttractionType type);
}
