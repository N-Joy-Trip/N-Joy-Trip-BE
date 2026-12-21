package com.njoytrip.application.attraction.required;

import java.util.List;

import com.njoytrip.application.attraction.provider.AttractionCandidateFinder.Criteria;

public interface AttractionVectorSearchIndex {

	List<Long> findCandidateIds(Criteria criteria, int size);

	class Unavailable extends RuntimeException {

		public Unavailable(Throwable cause) {
			super(cause);
		}
	}
}
