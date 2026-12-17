package com.njoytrip.application.attraction;

import java.util.List;

import com.njoytrip.domain.attraction.Attraction;

public record AttractionSlice(List<Attraction> content, Long nextCursor, boolean hasNext) {
}
