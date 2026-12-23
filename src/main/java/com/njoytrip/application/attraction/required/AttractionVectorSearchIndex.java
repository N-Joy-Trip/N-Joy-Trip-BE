package com.njoytrip.application.attraction.required;

import java.util.List;

import com.njoytrip.application.attraction.provider.AttractionCandidateFinder.Criteria;

public interface AttractionVectorSearchIndex {

	List<Long> findCandidateIds(Criteria criteria, int size);

	List<Long> findCandidateIds(Criteria criteria, int size, List<Long> eligibleIds);

	class Unavailable extends RuntimeException {

		public Unavailable(Throwable cause) {
			super(cause);
		}
	}
}
