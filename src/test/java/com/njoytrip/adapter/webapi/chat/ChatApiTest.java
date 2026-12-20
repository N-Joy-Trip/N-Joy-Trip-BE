package com.njoytrip.adapter.webapi.chat;

import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import com.njoytrip.NJoyTripTestConfiguration;
import com.njoytrip.application.auth.TokenClaims;
import com.njoytrip.application.auth.provider.TokenFinder;
import com.njoytrip.application.member.required.MemberRepository;
import com.njoytrip.application.trip.required.TripRepository;
import com.njoytrip.domain.member.MemberFixture;
import com.njoytrip.domain.member.Nickname;
import com.njoytrip.domain.trip.Trip;

import jakarta.servlet.http.Cookie;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = "chat.enabled=true")
@Import(NJoyTripTestConfiguration.class)
@Transactional
class ChatApiTest {

	@Autowired WebApplicationContext context;
	@Autowired MemberRepository members;
	@Autowired TripRepository trips;
	@Autowired ObjectMapper json;
	@MockitoBean TokenFinder tokenFinder;

	private MockMvc mvc;
	private Cookie owner;
	private String path;

	@BeforeEach
	void setUp() {
		mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
		long memberId = createMember();
		owner = accessCookie(memberId);
		long planId = trips.save(Trip.create(memberId, "서울 여행", null, null)).getId();
		path = "/api/trips/plans/" + planId + "/chat/messages";
	}

	@Test
	void acceptsAndFindsQuestion() throws Exception {
		var result = mvc.perform(authenticatedPost(owner)
				.contentType(MediaType.APPLICATION_JSON).content("{\"message\":\" 경복궁을 알려줘 \"}"))
			.andExpect(status().isAccepted())
			.andExpect(header().exists("Location"))
			.andExpect(jsonPath("$.status").value("PENDING"))
			.andReturn();

		mvc.perform(get(result.getResponse().getHeader("Location")).cookie(owner))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.question").value("경복궁을 알려줘"))
			.andExpect(jsonPath("$.status").value("PENDING"));
	}

	@Test
	void rejectsAccessWithoutOwnership() throws Exception {
		Cookie otherMember = accessCookie(createMember());

		mvc.perform(get(path)).andExpect(status().isUnauthorized());
		mvc.perform(get(path).cookie(otherMember)).andExpect(status().isNotFound());
		mvc.perform(authenticatedPost(otherMember)
				.contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"추천해 줘\"}"))
			.andExpect(status().isNotFound());
	}

	@Test
	void rejectsQuestionWithoutCsrf() throws Exception {
		mvc.perform(post(path).cookie(owner)
				.contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"추천해 줘\"}"))
			.andExpect(status().isForbidden());
	}

	@Test
	void rejectsBlankQuestionAndInvalidPageSize() throws Exception {
		mvc.perform(authenticatedPost(owner)
				.contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"   \"}"))
			.andExpect(status().isBadRequest());
		mvc.perform(get(path).cookie(owner).param("size", "51"))
			.andExpect(status().isBadRequest());
		mvc.perform(get(path).cookie(owner))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.content").isEmpty())
			.andExpect(jsonPath("$.hasNext").value(false));
	}

	private MockHttpServletRequestBuilder authenticatedPost(Cookie accessCookie) throws Exception {
		var response = mvc.perform(get("/api/auth/csrf")).andExpect(status().isOk()).andReturn().getResponse();
		var csrf = json.readTree(response.getContentAsString());
		return post(path).cookie(accessCookie, response.getCookie("XSRF-TOKEN"))
			.header(csrf.get("headerName").asText(), csrf.get("token").asText());
	}

	private long createMember() {
		String subject = UUID.randomUUID().toString();
		var member = MemberFixture.createMember(MemberFixture.createOAuthIdentity(subject));
		member.onboard(new Nickname("여행자" + subject.substring(0, 8)));
		return members.save(member).getId();
	}

	private Cookie accessCookie(long memberId) {
		String token = "access-" + memberId;
		given(tokenFinder.verifyAccessToken(token)).willReturn(new TokenClaims(
			UUID.randomUUID(), memberId, UUID.randomUUID(), Instant.now().plusSeconds(60)));
		return new Cookie("accessToken", token);
	}
}
