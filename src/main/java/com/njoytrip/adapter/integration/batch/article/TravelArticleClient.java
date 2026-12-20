package com.njoytrip.adapter.integration.batch.article;

import java.io.StringReader;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.parsers.DocumentBuilderFactory;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.UriComponentsBuilder;
import org.xml.sax.InputSource;

@Component
public class TravelArticleClient {

	private static final Pattern COT_ID = Pattern.compile("[?&]cotid=([0-9a-fA-F-]{36})");
	private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
	private final RestClient restClient;
	private final TravelArticleProperties properties;

	@Autowired
	public TravelArticleClient(TravelArticleProperties properties) {
		this(properties, createRestClient(properties));
	}

	TravelArticleClient(TravelArticleProperties properties, RestClient restClient) {
		this.properties = properties;
		this.restClient = restClient;
	}

	private static RestClient createRestClient(TravelArticleProperties properties) {
		SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
		factory.setConnectTimeout(properties.connectTimeout());
		factory.setReadTimeout(properties.readTimeout());
		return RestClient.builder().requestFactory(factory).build();
	}

	public List<String> listCotIds() {
		String xml = restClient.get().uri(properties.sitemapUrl()).retrieve().body(String.class);
		try {
			DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
			factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
			var document = factory.newDocumentBuilder().parse(new InputSource(new StringReader(xml)));
			var locations = document.getElementsByTagName("loc");
			List<String> ids = new ArrayList<>();
			for (int index = 0; index < locations.getLength(); index++) {
				Matcher matcher = COT_ID.matcher(locations.item(index).getTextContent());
				if (matcher.find()) {
					ids.add(matcher.group(1));
				}
			}
			return ids;
		} catch (Exception exception) {
			throw new IllegalStateException("여행기사 사이트맵을 읽을 수 없습니다.", exception);
		}
	}

	public TravelArticle fetch(String cotId) {
		var form = new LinkedMultiValueMap<String, String>();
		form.add("cmd", properties.detailCommand());
		form.add("cotid", cotId);
		form.add("otdid", properties.detailTypeId());

		DetailResponse response = restClient.post().uri(properties.detailUrl())
			.contentType(MediaType.APPLICATION_FORM_URLENCODED)
			.body(form)
			.retrieve().body(DetailResponse.class);
		if (response == null || response.body() == null) {
			throw new IllegalStateException("여행기사 상세 응답이 없습니다: " + cotId);
		}
		ArticleBody body = response.body();
		ArticleDetail detail = body.detail();
		if (detail == null || detail.title() == null || detail.createTime() == null) {
			throw new IllegalStateException("여행기사 상세 정보가 없습니다: " + cotId);
		}
		String url = UriComponentsBuilder.fromUri(properties.articleUrl())
			.queryParam("cotid", cotId)
			.build()
			.toUriString();
		return new TravelArticle(cotId, url, detail.title(), representativeImageUrl(detail.imgPath()),
			LocalDateTime.parse(detail.createTime(), DATE), readHeadings(body.subArticle()));
	}

	private String representativeImageUrl(String imgPath) {
		if (imgPath == null || imgPath.isBlank()) {
			return null;
		}
		UUID imageId;
		try {
			imageId = UUID.fromString(imgPath);
		} catch (IllegalArgumentException exception) {
			return null;
		}
		if (!imageId.toString().equalsIgnoreCase(imgPath)) {
			return null;
		}
		return UriComponentsBuilder.fromUri(properties.imageUrl())
			.queryParam("cmd", "VIEW")
			.queryParam("id", imageId)
			.build()
			.toUriString();
	}

	private List<String> readHeadings(List<ArticleSection> sections) {
		if (sections == null) {
			return List.of();
		}
		List<String> headings = new ArrayList<>();
		for (ArticleSection section : sections) {
			String heading = section.articleTitle();
			if (heading != null && !heading.isBlank()) {
				headings.add(heading.replaceAll("<[^>]+>", " ").strip());
			}
		}
		return headings;
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	private record DetailResponse(ArticleBody body) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	private record ArticleBody(ArticleDetail detail, List<ArticleSection> subArticle) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	private record ArticleDetail(String title, String createTime, String imgPath) {
	}

	@JsonIgnoreProperties(ignoreUnknown = true)
	private record ArticleSection(String articleTitle) {
	}
}
