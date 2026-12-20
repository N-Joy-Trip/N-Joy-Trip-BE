package com.njoytrip.adapter.webapi.attraction.dto;

import java.util.ArrayList;
import java.util.List;

import com.njoytrip.adapter.webapi.attraction.dto.request.ArticleCreateRequest;
import com.njoytrip.adapter.webapi.attraction.dto.request.AttractionCreateRequest;
import com.njoytrip.adapter.webapi.attraction.dto.request.AttractionUpdateRequest;
import com.njoytrip.adapter.webapi.attraction.dto.response.ArticleResponse;
import com.njoytrip.adapter.webapi.attraction.dto.response.AttractionResponse;
import com.njoytrip.adapter.webapi.attraction.dto.response.AttractionResponse.Fact;
import com.njoytrip.adapter.webapi.attraction.dto.response.AttractionSummaryResponse;
import com.njoytrip.domain.attraction.Article;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.Coordinate;
import com.njoytrip.domain.attraction.OperatingInfo;
import com.njoytrip.domain.common.Image;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AttractionMapper {

	public static Attraction toAttraction(AttractionCreateRequest request) {
		return Attraction.create(request.contentId(),
			request.name(),
			request.description(),
			toImage(request.imageUrl()), request.type(),
			new Coordinate(request.latitude(), request.longitude()), request.address(),
			new OperatingInfo(request.phoneNumber(), request.operatingHours(), request.closedDays(),
				request.parkingAvailable()));
	}

	public static List<Article> toArticles(AttractionCreateRequest request) {
		return toArticles(request.articles());
	}

	public static Attraction toAttraction(AttractionUpdateRequest request) {
		return Attraction.create(null, request.name(), request.description(),
			toImage(request.imageUrl()), request.type(),
			new Coordinate(request.latitude(), request.longitude()), request.address(),
			new OperatingInfo(request.phoneNumber(), request.operatingHours(),
				request.closedDays(), request.parkingAvailable()));
	}

	public static List<Article> toArticles(AttractionUpdateRequest request) {
		return toArticles(request.articles());
	}

	public static AttractionResponse toResponse(Attraction attraction, List<Article> articles) {
		OperatingInfo info = attraction.getOperatingInfo();
		if (info == null) {
			info = new OperatingInfo(null, null, null, null);
		}
		return new AttractionResponse(
			attraction.getId(), attraction.getContentId(), attraction.getName(), attraction.getDescription(),
			imageUrl(attraction.getImage()), attraction.getType(),
			attraction.getCoordinate().latitude(), attraction.getCoordinate().longitude(),
			attraction.getAddress(), info.operatingHours(), info.closedDays(),
			info.phoneNumber(), info.parkingAvailable(), operatingFacts(info),
			articles.stream().map(article -> new ArticleResponse(article.getUrl(), article.getTitle(),
				imageUrl(article.getImage()), article.getPublishedAt())).toList());
	}

	public static AttractionSummaryResponse toSummaryResponse(Attraction attraction) {
		return new AttractionSummaryResponse(attraction.getId(), attraction.getName(), attraction.getAddress(),
			imageUrl(attraction.getImage()), attraction.getCoordinate().latitude(),
			attraction.getCoordinate().longitude(), attraction.getType());
	}

	private static List<Fact> operatingFacts(OperatingInfo info) {
		var facts = new ArrayList<Fact>();
		addFact(facts, "운영 기간", info.operatingPeriod());
		addFact(facts, "예약 안내", info.reservationGuide());
		addFact(facts, "부대시설", info.facilities());
		String start = info.eventStartDate();
		String end = info.eventEndDate();
		if (start != null && end != null && !start.equals(end)) {
			addFact(facts, "행사 기간", start + " ~ " + end);
		} else {
			addFact(facts, "행사 날짜", start);
		}
		addFact(facts, "행사 장소", info.eventPlace());
		addFact(facts, "이용요금", info.usageFee());
		return List.copyOf(facts);
	}

	private static void addFact(List<Fact> facts, String label, String value) {
		if (value != null) {
			facts.add(new Fact(label, value));
		}
	}

	private static List<Article> toArticles(List<ArticleCreateRequest> requests) {
		if (requests == null) {
			return List.of();
		}
		return requests.stream().map(AttractionMapper::toArticle).toList();
	}

	private static Article toArticle(ArticleCreateRequest request) {
		return Article.create(request.url(), request.title(), toImage(request.imageUrl()), request.publishedAt());
	}

	private static Image toImage(String url) {
		if (url == null) {
			return null;
		}
		return new Image(url);
	}

	private static String imageUrl(Image image) {
		return image == null ? null : image.url();
	}

}
