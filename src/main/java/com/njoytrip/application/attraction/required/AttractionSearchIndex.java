package com.njoytrip.application.attraction.required;

import java.util.List;

import com.njoytrip.application.attraction.provider.AttractionSearch.Criteria;
import com.njoytrip.application.attraction.provider.AttractionSearch.Page;
import com.njoytrip.application.attraction.provider.AttractionSearch.Result;
import com.njoytrip.domain.attraction.enums.AttractionType;

public interface AttractionSearchIndex {

	Page find(Criteria criteria);

	List<Result> suggest(String query, AttractionType type);
}
