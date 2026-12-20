package com.njoytrip.adapter.integration.search;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.njoytrip.application.attraction.provider.AttractionSearch.Area;
import com.njoytrip.application.attraction.provider.AttractionSearch.Criteria;
import com.njoytrip.application.attraction.provider.AttractionSearch.Page;
import com.njoytrip.application.attraction.provider.AttractionSearch.Result;
import com.njoytrip.application.attraction.required.AttractionSearchIndex;
import com.njoytrip.application.common.BusinessException;
import com.njoytrip.application.common.CommonErrorCode;
import com.njoytrip.domain.attraction.enums.AttractionType;

import tools.jackson.databind.JsonNode;

@Component
@ConditionalOnProperty(name = "attraction.search.enabled", havingValue = "true")
class ElasticsearchAttractionSearch implements AttractionSearchIndex {

	static final String ALIAS = "njoytrip-attractions";
	private static final int SUGGESTION_LIMIT = 6;
	private static final double MIN_KEYWORD_RADIUS_KM = 5;
	private static final Map<String, List<String>> SUMMARY_FIELDS = Map.of("excludes", List.of("description"));
	private static final Map<String, String> ID_SORT = Map.of("attractionId", "desc");

	private final RestClient restClient;

	ElasticsearchAttractionSearch(@Qualifier("attractionSearchClient") RestClient restClient) {
		this.restClient = restClient;
	}

	@Override
	public Page find(Criteria criteria) {
		List<Object> filters = filters(criteria.type());
		Area area = criteria.area();
		if (area != null) {
			filters.add(locationFilter(area, criteria.query().isBlank()));
		}
		var body = new LinkedHashMap<String, Object>();
		body.put("size", criteria.size() + 1);
		body.put("track_total_hits", false);
		body.put("_source", SUMMARY_FIELDS);
		body.put("query", Map.of("bool", Map.of("must", List.of(textQuery(criteria.query())), "filter", filters)));
		body.put("sort", List.of(primarySort(area), ID_SORT));
		if (criteria.cursor() != null) {
			body.put("search_after", cursor(criteria.cursor()));
		}

		JsonNode hits = search(body);
		boolean hasNext = hits.size() > criteria.size();
		int count = Math.min(hits.size(), criteria.size());
		List<Result> results = new ArrayList<>(count);
		for (int i = 0; i < count; i++) {
			JsonNode hit = hits.get(i);
			Double distance = area == null ? null : hit.path("sort").get(0).asDouble();
			results.add(result(hit, distance));
		}
		String nextCursor = hasNext ? encodeCursor(hits.get(count - 1).path("sort")) : null;
		return new Page(results, nextCursor, hasNext);
	}

	@Override
	public List<Result> suggest(String query, AttractionType type) {
		var prefix = Map.of("multi_match", Map.of("query", query, "type", "bool_prefix", "operator", "and",
			"fields", List.of("nameSuggest^3", "nameSuggest._2gram^3", "nameSuggest._3gram^3",
				"addressSuggest", "addressSuggest._2gram", "addressSuggest._3gram")));
		var exactName = Map.of("term", Map.of("name.exact", Map.of("value", query, "boost", 12)));
		var compactPrefix = Map.of("match_bool_prefix", Map.of("name.compact", query));
		var suggestions = Map.of("bool", Map.of("filter", filters(type), "minimum_should_match", 1,
			"should", List.of(prefix, compactPrefix, compactExactName(query), exactName)));
		JsonNode hits = search(Map.of("size", SUGGESTION_LIMIT, "track_total_hits", false,
			"_source", SUMMARY_FIELDS, "query", suggestions,
			"sort", List.of(Map.of("_score", "desc"), ID_SORT)));
		List<Result> results = new ArrayList<>(hits.size());
		hits.forEach(hit -> results.add(result(hit, null)));
		return results;
	}

	private Map<String, Object> textQuery(String query) {
		if (query.isBlank()) {
			return Map.of("match_all", Map.of());
		}
		var match = Map.of("multi_match", Map.of("query", query, "type", "cross_fields", "operator", "and",
			"fields", List.of("name^4", "address", "categoryName", "description^0.5")));
		return Map.of("bool", Map.of("minimum_should_match", 1, "should", List.of(match, compactExactName(query),
			Map.of("match_phrase", Map.of("name", Map.of("query", query, "boost", 4))),
			Map.of("term", Map.of("name.exact", Map.of("value", query, "boost", 8))))));
	}

	private Map<String, Object> compactExactName(String query) {
		return Map.of("match", Map.of("name.compact", Map.of("query", query, "boost", 24)));
	}

	private List<Object> filters(AttractionType type) {
		List<Object> filters = new ArrayList<>();
		if (type != null) {
			filters.add(Map.of("term", Map.of("type", type.name())));
		}
		return filters;
	}

	private Object primarySort(Area area) {
		if (area == null) {
			return Map.of("_score", "desc");
		}
		return Map.of("_geo_distance", Map.of("location", point(area.latitude(), area.longitude()),
			"order", "asc", "unit", "km"));
	}

	private Map<String, Object> locationFilter(Area area, boolean browseViewport) {
		if (browseViewport) {
			return Map.of("geo_bounding_box", Map.of("location", Map.of(
				"top_left", point(area.north(), area.west()), "bottom_right", point(area.south(), area.east()))));
		}
		return Map.of("geo_distance", Map.of("distance", keywordRadiusKm(area) + "km",
			"location", point(area.latitude(), area.longitude())));
	}

	private double keywordRadiusKm(Area area) {
		double latitude = Math.max(area.north() - area.latitude(), area.latitude() - area.south());
		double longitude = Math.max(area.east() - area.longitude(), area.longitude() - area.west());
		double horizontal = longitude * Math.cos(Math.toRadians(area.latitude()));
		return Math.max(MIN_KEYWORD_RADIUS_KM, Math.hypot(latitude, horizontal) * 111.195 * 1.5);
	}

	private Map<String, Double> point(double latitude, double longitude) {
		return Map.of("lat", latitude, "lon", longitude);
	}

	private JsonNode search(Map<String, ?> body) {
		JsonNode response = restClient.post().uri("/" + ALIAS + "/_search").contentType(MediaType.APPLICATION_JSON)
			.body(body).retrieve().body(JsonNode.class);
		return Objects.requireNonNull(response).path("hits").path("hits");
	}

	private Result result(JsonNode hit, Double distance) {
		var source = hit.path("_source");
		var point = source.path("location");
		return new Result(source.path("attractionId").asLong(), source.path("name").asString(),
			source.path("address").asString(), source.path("imageUrl").asString(null), point.path("lat").asDouble(),
			point.path("lon").asDouble(), AttractionType.valueOf(source.path("type").asString()), distance);
	}

	private String encodeCursor(JsonNode sort) {
		return sort.get(0).asString() + "," + sort.get(1).asString();
	}

	private List<Number> cursor(String cursor) {
		try {
			String[] parts = cursor.split(",", -1);
			if (parts.length == 2) {
				double primary = Double.parseDouble(parts[0]);
				long id = Long.parseLong(parts[1]);
				if (Double.isFinite(primary) && primary >= 0 && id > 0) {
					return List.of(primary, id);
				}
			}
		} catch (NumberFormatException ignored) {
			// The cursor may have been edited or truncated by the caller.
		}
		throw new BusinessException(CommonErrorCode.INVALID_REQUEST);
	}
}
