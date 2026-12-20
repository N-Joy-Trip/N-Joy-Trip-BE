package com.njoytrip.adapter.integration.batch.attraction;

import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.HtmlUtils;
import org.springframework.web.util.UriComponentsBuilder;

import com.njoytrip.application.attraction.required.AttractionDetailsSource;
import com.njoytrip.application.attraction.required.AttractionDetailsSourceException;
import com.njoytrip.domain.attraction.OperatingInfo;
import com.njoytrip.domain.attraction.enums.AttractionType;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.JsonNodeFactory;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

@Slf4j
@RequiredArgsConstructor
class AttractionApiClient implements AttractionDetailsSource {

	private static final int PAGE_SIZE = 1000;

	private final RestClient restClient;
	private final String baseUrl;
	private final String serviceKey;

	boolean isConfigured() {
		return !serviceKey.isBlank();
	}

	Map<String, TourAttraction> listAttractions(TourContentType type) {
		if (!isConfigured()) {
			throw new IllegalStateException("TOUR_API_KEY가 설정되지 않았습니다.");
		}
		Page first = fetchPage(type, 1);
		int totalCount = first.totalCount();
		int lastPage = Math.ceilDiv(totalCount, PAGE_SIZE);
		Map<String, TourAttraction> attractions = new LinkedHashMap<>();
		int missingIds = addPage(attractions, first, 1);
		for (int page = 2; page <= lastPage; page++) {
			Page next = fetchPage(type, page);
			if (next.totalCount() != totalCount) {
				throw new IllegalStateException("TourAPI 조회 중 전체 건수가 변경되었습니다.");
			}
			missingIds += addPage(attractions, next, page);
		}
		if (attractions.size() + missingIds != totalCount) {
			throw new IllegalStateException("TourAPI 전체 건수와 수신한 콘텐츠 수가 다릅니다.");
		}
		if (missingIds > 0) {
			log.warn("콘텐츠 ID가 없는 관광지 제외 건수={}", missingIds);
		}
		return attractions;
	}

	@Override
	public Optional<String> findOverview(String contentId) {
		var items = findItems(requestUri("/detailCommon2"), contentId);
		return Optional.ofNullable(text(items.path(0), "overview"));
	}

	@Override
	public Optional<OperatingInfo> findOperatingInfo(String contentId, AttractionType attractionType) {
		TourContentType type = TourContentType.from(attractionType);
		var items = findItems(requestUri("/detailIntro2").queryParam("contentTypeId", type.getId()), contentId);
		if (items.isEmpty()) {
			if (type == TourContentType.LEISURE_SPORTS) {
				return leisureInfo(contentId, type);
			}
			return Optional.empty();
		}

		JsonNode item = items.path(0);
		var info = new OperatingInfo(text(item, type.getPhoneField()), openingHours(item, type),
			text(item, type.getClosedDaysField()), parking(text(item, type.getParkingField())));
		return Optional.of(operatingInfo(info, item, type));
	}

	private Optional<OperatingInfo> leisureInfo(String contentId, TourContentType type) {
		var items = findItems(requestUri("/detailInfo2").queryParam("contentTypeId", type.getId()), contentId);
		Map<String, String> values = new LinkedHashMap<>();
		for (JsonNode item : items) {
			String label = text(item, "infoname");
			String value = text(item, "infotext");
			if (label != null && value != null) {
				values.merge(label.replace(" ", ""), value, (first, next) -> first + "\n" + next);
			}
		}
		String reservation = values.get("예약안내");
		String fee = values.get("이용요금");
		String facilities = values.get("부대시설");
		if (reservation == null && fee == null && facilities == null) {
			return Optional.empty();
		}
		return Optional.of(new OperatingInfo(null, null, null, null, null, reservation, fee, facilities, null, null, null));
	}

	private OperatingInfo operatingInfo(OperatingInfo info, JsonNode item, TourContentType type) {
		return switch (type) {
			case LEISURE_SPORTS -> new OperatingInfo(info.phoneNumber(), info.operatingHours(), info.closedDays(),
				info.parkingAvailable(), text(item, "openperiod"), text(item, "reservation"),
				text(item, "usefeeleports"), null, null, null, null);
			case FESTIVAL -> new OperatingInfo(info.phoneNumber(), info.operatingHours(), info.closedDays(),
				info.parkingAvailable(), null, null, text(item, "usetimefestival"), null,
				formatDate(text(item, "eventstartdate")), formatDate(text(item, "eventenddate")), text(item, "eventplace"));
			default -> info;
		};
	}

	private String formatDate(String date) {
		if (date == null || !date.matches("[0-9]{8}")) {
			return date;
		}
		return date.substring(0, 4) + "." + date.substring(4, 6) + "." + date.substring(6);
	}

	private JsonNode findItems(UriComponentsBuilder builder, String contentId) {
		if (!isConfigured()) {
			throw new AttractionDetailsSourceException("TOUR_API_KEY가 설정되지 않았습니다.");
		}
		URI uri = builder.queryParam("contentId", "{contentId}")
			.encode()
			.buildAndExpand(serviceKey, contentId)
			.toUri();
		try {
			JsonNode detail = restClient.get().uri(uri).retrieve().body(JsonNode.class);
			if (detail != null) {
				JsonNode response = detail.path("response");
				JsonNode items = response.path("body").path("items");
				if ("0000".equals(response.path("header").path("resultCode").asString(""))) {
					if (items.path("item").isArray()) {
						return items.path("item");
					}
					if (items.isString() && items.asString().isBlank()) {
						return JsonNodeFactory.instance.arrayNode();
					}
				}
			}
		} catch (RestClientResponseException exception) {
			throw new AttractionDetailsSourceException("TourAPI HTTP 상태=" + exception.getStatusCode().value());
		} catch (RestClientException exception) {
			throw new AttractionDetailsSourceException("TourAPI 호출 실패 유형=" + exception.getClass().getSimpleName());
		}
		throw new AttractionDetailsSourceException("TourAPI 상세 응답 형식 또는 결과 코드 오류");
	}

	private String openingHours(JsonNode item, TourContentType type) {
		if (type != TourContentType.ACCOMMODATION) {
			return text(item, type.getHoursField());
		}
		String checkIn = text(item, "checkintime");
		String checkOut = text(item, "checkouttime");
		if (checkIn != null && checkOut != null) {
			return "체크인 " + checkIn + "\n체크아웃 " + checkOut;
		}
		if (checkIn != null) {
			return "체크인 " + checkIn;
		}
		if (checkOut != null) {
			return "체크아웃 " + checkOut;
		}
		return null;
	}

	private String text(JsonNode item, String field) {
		String value = HtmlUtils.htmlUnescape(item.path(field).asString(""))
			.replaceAll("(?i)<br\\s*/?>", "\n")
			.replaceAll("<[^>]*>", "")
			.strip();
		if (value.isBlank() || "-".equals(value)) {
			return null;
		}
		return value;
	}

	private Boolean parking(String value) {
		if (value == null) {
			return null;
		}
		if (value.contains("불가") || value.contains("없음")) {
			return false;
		}
		if (value.contains("가능") || value.contains("있음") || value.contains("주차장")) {
			return true;
		}
		return null;
	}

	private Page fetchPage(TourContentType type, int page) {
		URI uri = requestUri("/areaBasedList2")
			.queryParam("contentTypeId", type.getId())
			.queryParam("arrange", "C")
			.queryParam("numOfRows", PAGE_SIZE)
			.queryParam("pageNo", page)
			.encode()
			.buildAndExpand(serviceKey)
			.toUri();
		Envelope envelope;
		try {
			envelope = restClient.get().uri(uri).retrieve().body(Envelope.class);
		} catch (RestClientException exception) {
			// The HTTP exception may contain the service key in the request URL.
			throw new IllegalStateException("TourAPI 요청 실패 (페이지 " + page + ")");
		}
		Response response = null;
		if (envelope != null) {
			response = envelope.response();
		}
		if (response == null || !response.successful()) {
			throw new IllegalStateException("TourAPI 응답 오류 (페이지 " + page + ")");
		}
		return response.body();
	}

	private UriComponentsBuilder requestUri(String path) {
		return UriComponentsBuilder.fromUriString(baseUrl)
			.path(path)
			.queryParam("serviceKey", "{key}")
			.queryParam("MobileOS", "ETC")
			.queryParam("MobileApp", "NJoyTrip")
			.queryParam("_type", "json");
	}

	private int addPage(Map<String, TourAttraction> attractions, Page page, int pageNumber) {
		if (page.items() == null || page.items().item() == null) {
			return 0;
		}
		int missingIds = 0;
		for (TourAttraction attraction : page.items().item()) {
			String contentId = attraction.contentid();
			if (contentId == null || contentId.isBlank()) {
				missingIds++;
				continue;
			}
			if (attractions.putIfAbsent(contentId, attraction) != null) {
				throw new IllegalStateException("TourAPI에서 중복된 콘텐츠 ID를 반환했습니다. 페이지 " + pageNumber
					+ ", 콘텐츠 ID " + contentId);
			}
		}
		return missingIds;
	}

	record TourAttraction(String contentid, String title, String addr1,
						  Double mapy, Double mapx, String firstimage, Integer contenttypeid) {
	}

	private record Envelope(Response response) {
	}

	private record Response(Header header, Page body) {

		boolean successful() {
			return header != null && "0000".equals(header.resultCode()) && body != null;
		}
	}

	private record Header(String resultCode) {
	}

	private record Page(int totalCount, Items items) {
	}

	private record Items(List<TourAttraction> item) {
	}
}
