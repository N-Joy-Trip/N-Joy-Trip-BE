package com.njoytrip.adapter.webapi.attraction;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import com.njoytrip.application.attraction.provider.AttractionFinder;
import com.njoytrip.application.attraction.AttractionDetails;
import com.njoytrip.application.attraction.AttractionSlice;
import com.njoytrip.application.attraction.provider.AttractionRegister;
import com.njoytrip.domain.attraction.Article;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.Coordinate;
import com.njoytrip.domain.attraction.OperatingInfo;
import com.njoytrip.domain.attraction.enums.AttractionType;
import com.njoytrip.domain.common.Image;

class AttractionApiTest {

	private final AttractionRegister register = mock(AttractionRegister.class);
	private final AttractionFinder finder = mock(AttractionFinder.class);
	private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new AttractionApi(register, finder)).build();

	@Test
	void create() throws Exception {
		Attraction attraction = attraction();
		given(register.create(any(), any())).willReturn(attraction);
		given(finder.findArticles(1L)).willReturn(List.of(article()));

		mvc.perform(post("/api/attractions").contentType(MediaType.APPLICATION_JSON).content(request()))
			.andExpect(status().isCreated())
			.andExpect(header().string("Location", "/api/attractions/1"))
			.andExpect(jsonPath("$.name").value("서울 관광지"))
			.andExpect(jsonPath("$.articles[0].title").value("관련 기사"));
	}

	@Test
	void searchAndFindById() throws Exception {
		Attraction attraction = attraction();
		given(finder.search("서울", AttractionType.TOURIST_SPOT, null, 20))
			.willReturn(new AttractionSlice(List.of(attraction), null, false));
		given(finder.findById(1L)).willReturn(attraction);
		given(finder.findDetails(attraction)).willReturn(new AttractionDetails("TourAPI 관광지 소개",
			new OperatingInfo(null, "09:00–18:00", "월요일", true)));
		given(finder.findArticles(1L)).willReturn(List.of(article()));

		mvc.perform(get("/api/attractions").param("name", "서울").param("type", "TOURIST_SPOT"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content[0].attractionId").value(1))
			.andExpect(jsonPath("$.hasNext").value(false));
		mvc.perform(get("/api/attractions/1"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.description").value("TourAPI 관광지 소개"))
			.andExpect(jsonPath("$.operatingHours").value("09:00–18:00"))
			.andExpect(jsonPath("$.articles[0].url").value("https://example.com/news"));
	}

	@Test
	void updateAndDelete() throws Exception {
		given(register.update(eq(1L), any(), any())).willReturn(attraction());
		given(finder.findArticles(1L)).willReturn(List.of());

		mvc.perform(patch("/api/attractions/1").contentType(MediaType.APPLICATION_JSON).content(request()))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.articles.length()").value(0));
		mvc.perform(delete("/api/attractions/1"))
			.andExpect(status().isNoContent());
		then(register).should().delete(1L);
	}

	private Attraction attraction() {
		Attraction attraction = Attraction.create("123", "서울 관광지", "설명",
			new Image("https://example.com/image.jpg"), AttractionType.TOURIST_SPOT,
			new Coordinate(37.5, 127.0), "서울",
			new OperatingInfo("02-1234-1234", "09:00-18:00", "월요일", true));
		ReflectionTestUtils.setField(attraction, "id", 1L);
		return attraction;
	}

	private Article article() {
		return Article.create("https://example.com/news", "관련 기사", null, null);
	}

	private String request() {
		return """
			{"contentId":"123","name":"서울 관광지","description":"설명",
			 "type":"TOURIST_SPOT","latitude":37.5,"longitude":127.0,
			 "address":"서울","articles":[{"url":"https://example.com/news","title":"관련 기사"}]}
			""";
	}
}
