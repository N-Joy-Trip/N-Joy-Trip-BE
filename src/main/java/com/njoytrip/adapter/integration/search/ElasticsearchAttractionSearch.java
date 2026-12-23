package com.njoytrip.adapter.integration.search;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import com.njoytrip.application.attraction.provider.AttractionCandidateFinder;
import com.njoytrip.application.attraction.provider.AttractionCandidateFinder.Ranking;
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
	private static final List<Map<String, Map<String, String>>> EXCLUDED_TYPES =
		List.of(Map.of("term", Map.of("type", AttractionType.FESTIVAL.name())));
	private static final double MIN_KEYWORD_RADIUS_KM = 5;
	private static final Pattern SPACES = Pattern.compile("(?U)\\s+");
	private static final Pattern WORD = Pattern.compile("[\\p{L}\\p{N}]+");
	private static final Pattern SHORT_ADDRESS_WORD = Pattern.compile("[가-힣]{2}");
	private static final Pattern TYPO_ADDRESS_WORD = Pattern.compile("[가-힣]{3,}[가-힣0-9]*");
	private static final Map<String, List<String>> SUMMARY_FIELDS =
		Map.of("excludes", List.of("description", "nameJamo", "addressJamo", "addressPrefixJamo"));
	private static final Map<String, String> ID_SORT = Map.of("attractionId", "desc");

	private final RestClient restClient;

	ElasticsearchAttractionSearch(@Qualifier("attractionSearchClient") RestClient restClient) {
		this.restClient = restClient;
	}

	@Override
	public List<Long> findCandidateIds(AttractionCandidateFinder.Criteria criteria, int size) {
		List<Object> filters = new ArrayList<>();
		filters.add(AttractionCandidateFilters.filter(criteria));
		if (criteria.center() != null) {
			var center = criteria.center();
			filters.add(Map.of("geo_distance", Map.of("distance", AttractionCandidateFinder.Criteria.NEARBY_RADIUS_KM + "km",
				"location", point(center.latitude(), center.longitude()))));
		}
		Map<String, Object> query;
		if (criteria.cafeRequested()) {
			filters.add(Map.of("bool", Map.of("minimum_should_match", 1, "should", List.of(
				keywordMatch("카페"), keywordMatch("커피"), keywordMatch("cafe"), keywordMatch("coffee")))));
			query = Map.of("bool", Map.of("should", candidateText(criteria.query(), criteria.ranking()), "filter", filters));
		} else {
			query = Map.of("bool", Map.of("must", candidateText(criteria.query(), criteria.ranking()), "filter",
				criteria.center() == null ? filters.getFirst() : filters));
		}
		var sort = criteria.center() != null && criteria.ranking() == Ranking.NEAREST
			? Map.of("_geo_distance", Map.of("location", point(criteria.center().latitude(), criteria.center().longitude()),
				"order", "asc", "unit", "km"))
			: Map.of("_score", "desc");
		JsonNode hits = search(Map.of("size", size, "track_total_hits", false, "_source", List.of("attractionId"),
			"query", query, "sort", List.of(sort, ID_SORT)));
		List<Long> ids = new ArrayList<>(hits.size());
		hits.forEach(hit -> ids.add(hit.path("_source").path("attractionId").asLong()));
		return ids;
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
		body.put("query", Map.of("bool", Map.of("must", List.of(textQuery(criteria.query())), "filter", filters, "must_not", EXCLUDED_TYPES)));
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
		List<Object> clauses = new ArrayList<>(List.of(prefix, compactPrefix, compactExactName(query), exactName));
		addTypoMatches(clauses, query);
		addAddressTypoMatch(clauses, query);
		var suggestions = Map.of("bool", Map.of("filter", filters(type), "must_not", EXCLUDED_TYPES, "minimum_should_match", 1,
			"should", rankMatches(query, clauses)));
		JsonNode hits = search(Map.of("size", SUGGESTION_LIMIT, "track_total_hits", false,
			"_source", SUMMARY_FIELDS, "query", suggestions,
			"sort", List.of(Map.of("_score", "desc"), ID_SORT)));
		List<Result> results = new ArrayList<>(hits.size());
		hits.forEach(hit -> results.add(result(hit, null)));
		return results;
	}

	private Map<String, Object> candidateText(String query, Ranking ranking) {
		var lexical = textQuery(query);
		return switch (ranking) {
			case BALANCED, NEAREST -> lexical;
			case PLACE_NAME -> Map.of("bool", Map.of("must", lexical, "should",
				Map.of("constant_score", Map.of("filter", compactExactName(query), "boost", 80))));
			case SEMANTIC -> Map.of("bool", Map.of("should", List.of(lexical,
				Map.of("match", Map.of("description", Map.of("query", query, "minimum_should_match", "2<70%", "boost", 3)))),
				"minimum_should_match", 1));
		};
	}

	private Map<String, Object> textQuery(String query) {
		if (query.isBlank()) {
			return Map.of("match_all", Map.of());
		}
		List<Object> clauses = new ArrayList<>(List.of(keywordMatch(query), compactExactName(query),
			Map.of("match_phrase", Map.of("name", Map.of("query", query, "boost", 4))),
			Map.of("term", Map.of("name.exact", Map.of("value", query, "boost", 8)))));
		addTypoMatches(clauses, query);
		addAddressTypoMatch(clauses, query);
		return Map.of("bool", Map.of("minimum_should_match", 1, "should", rankMatches(query, clauses)));
	}

	private void addTypoMatches(List<Object> clauses, String query) {
		String compact = SPACES.matcher(query).replaceAll("");
		if (compact.codePointCount(0, compact.length()) < 3) {
			return;
		}

		clauses.add(Map.of("fuzzy", Map.of("nameJamo", Map.of("value", nameJamo(compact), "fuzziness", 1,
			"prefix_length", 1, "max_expansions", 15, "boost", 2))));
		clauses.add(Map.of("match", Map.of("name.typoPrefix", Map.of("query", compact, "fuzziness", 1,
			"max_expansions", 15, "boost", 0.2))));
	}

	private Map<String, Object> keywordMatch(String query) {
		return Map.of("multi_match", Map.of("query", query, "type", "cross_fields", "operator", "and",
			"fields", List.of("name^4", "address", "categoryName", "description^0.5")));
	}

	private void addAddressTypoMatch(List<Object> clauses, String query) {
		List<String> words = WORD.matcher(query).results().map(MatchResult::group).toList();
		List<Object> addressMatches = new ArrayList<>();
		List<Object> required = new ArrayList<>();
		for (String word : words) {
			var exact = keywordMatch(word);
			if (!TYPO_ADDRESS_WORD.matcher(word).matches()) {
				required.add(exact);
				continue;
			}
			var fuzzy = Map.of("fuzzy", Map.of("addressJamo",
				Map.of("value", nameJamo(word), "fuzziness", 1, "prefix_length", 1, "max_expansions", 10)));
			addressMatches.add(fuzzy);
			required.add(Map.of("dis_max", Map.of("queries", List.of(exact, fuzzy))));
		}
		if (!addressMatches.isEmpty()) {
			clauses.add(Map.of("bool", Map.of("must", required, "filter", Map.of("bool",
				Map.of("should", addressMatches, "minimum_should_match", 1)), "boost", 1.5)));
		}
	}

	private List<Object> rankMatches(String query, List<Object> clauses) {
		if (!SHORT_ADDRESS_WORD.matcher(query).matches()) {
			return clauses;
		}
		String prefix = nameJamo(query);
		var lexical = Map.of("bool", Map.of("should", clauses, "minimum_should_match", 1, "boost", 0.01));
		var name = Map.of("match_bool_prefix", Map.of("name.compact", query));
		var address = Map.of("term", Map.of("addressPrefixJamo", prefix));
		var fuzzyAddress = Map.of("fuzzy", Map.of("addressPrefixJamo",
			Map.of("value", prefix, "fuzziness", 1, "max_expansions", 20)));
		return List.of(lexical, exactPrefix(name), exactPrefix(address), fuzzyAddress);
	}

	private Map<String, Object> exactPrefix(Map<String, ?> query) {
		return Map.of("constant_score", Map.of("filter", query, "boost", 12));
	}

	static List<String> addressJamo(String address) {
		return WORD.matcher(address).results().map(MatchResult::group)
			.filter(word -> TYPO_ADDRESS_WORD.matcher(word).matches())
			.map(ElasticsearchAttractionSearch::nameJamo).distinct().toList();
	}

	static List<String> addressPrefixJamo(String address) {
		return WORD.matcher(address).results().map(MatchResult::group)
			.filter(word -> word.length() >= 2).map(word -> word.substring(0, 2))
			.filter(prefix -> SHORT_ADDRESS_WORD.matcher(prefix).matches())
			.map(ElasticsearchAttractionSearch::nameJamo).distinct().toList();
	}

	static String nameJamo(String name) {
		String compact = SPACES.matcher(name).replaceAll("").toLowerCase(Locale.ROOT);
		return Normalizer.normalize(compact, Normalizer.Form.NFD);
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
