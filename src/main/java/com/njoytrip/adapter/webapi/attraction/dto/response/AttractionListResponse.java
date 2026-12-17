package com.njoytrip.adapter.webapi.attraction.dto.response;

import java.util.List;

public record AttractionListResponse(List<AttractionSummaryResponse> content, Long nextCursor, boolean hasNext) {
}
