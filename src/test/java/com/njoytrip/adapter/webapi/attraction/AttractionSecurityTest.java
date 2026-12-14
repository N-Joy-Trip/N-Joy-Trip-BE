package com.njoytrip.adapter.webapi.attraction;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.njoytrip.application.attraction.provider.AttractionFinder;
import com.njoytrip.application.attraction.provider.AttractionRegister;
import com.njoytrip.application.auth.TokenClaims;
import com.njoytrip.application.auth.provider.TokenFinder;
import com.njoytrip.application.member.MemberQueryService;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.Coordinate;
import com.njoytrip.domain.attraction.OperatingInfo;
import com.njoytrip.domain.attraction.enums.AttractionType;
import com.njoytrip.domain.member.Member;
import com.njoytrip.domain.member.enums.MemberRole;

import jakarta.servlet.http.Cookie;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest
class AttractionSecurityTest {

	@Autowired
	WebApplicationContext context;

	@Autowired
	ObjectMapper objectMapper;

	@MockitoBean
	TokenFinder tokenFinder;

	@MockitoBean
	MemberQueryService memberFinder;

	@MockitoBean
	AttractionRegister register;

	@MockitoBean
	AttractionFinder finder;

	@Test
	void adminCanCreateWithCsrfResponse() throws Exception {
		MockMvc mvc = mvc();
		authenticate(MemberRole.ADMIN);
		Attraction attraction = Attraction.create(null, "관광지", null, null,
			AttractionType.TOURIST_SPOT, new Coordinate(37.5, 127.0), "서울",
			new OperatingInfo(null, null, null, null));
		ReflectionTestUtils.setField(attraction, "id", 7L);
		given(register.create(any(), any())).willReturn(attraction);
		given(finder.findArticles(7L)).willReturn(List.of());

		var csrf = mvc.perform(get("/api/auth/csrf")).andExpect(status().isOk()).andReturn().getResponse();
		String token = objectMapper.readTree(csrf.getContentAsString()).get("token").asText();
		String header = objectMapper.readTree(csrf.getContentAsString()).get("headerName").asText();

		mvc.perform(post("/api/attractions")
			.cookie(csrf.getCookie("XSRF-TOKEN"), new Cookie("accessToken", "valid"))
			.header(header, token)
			.contentType(MediaType.APPLICATION_JSON).content(request()))
			.andExpect(status().isCreated());
	}

	@Test
	void userCannotCreateAttraction() throws Exception {
		MockMvc mvc = mvc();
		authenticate(MemberRole.USER);
		var csrf = mvc.perform(get("/api/auth/csrf")).andExpect(status().isOk()).andReturn().getResponse();
		String token = objectMapper.readTree(csrf.getContentAsString()).get("token").asText();
		String header = objectMapper.readTree(csrf.getContentAsString()).get("headerName").asText();

		mvc.perform(post("/api/attractions")
			.cookie(csrf.getCookie("XSRF-TOKEN"), new Cookie("accessToken", "valid"))
			.header(header, token)
			.contentType(MediaType.APPLICATION_JSON).content(request()))
			.andExpect(status().isForbidden());
		then(register).should(never()).create(any(), any());
	}

	private void authenticate(MemberRole role) {
		given(tokenFinder.verifyAccessToken("valid")).willReturn(new TokenClaims(
			UUID.randomUUID(), 1L, UUID.randomUUID(), Instant.now().plusSeconds(60)));
		Member member = mock(Member.class);
		given(memberFinder.findById(1L)).willReturn(member);
		given(member.isActive()).willReturn(true);
		given(member.getRole()).willReturn(role);
	}

	private MockMvc mvc() {
		return MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
	}

	private String request() {
		return """
			{"name":"관광지","type":"TOURIST_SPOT","latitude":37.5,
			 "longitude":127.0,"address":"서울","articles":[]}
			""";
	}
}
