package com.njoytrip.adapter.webapi.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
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
import com.njoytrip.application.chat.ChatMessageFinished;
import com.njoytrip.application.chat.ChatMessageProgress;
import com.njoytrip.application.chat.required.ChatMessageWorkRepository;
import com.njoytrip.application.member.required.MemberRepository;
import com.njoytrip.application.trip.required.TripRepository;
import com.njoytrip.application.chat.required.ChatBot;
import com.njoytrip.application.chat.required.ChatQuestionInterpreter;
import com.njoytrip.domain.attraction.enums.AttractionType;
import com.njoytrip.domain.chat.ChatRecommendation;
import com.njoytrip.domain.chat.enums.ChatMessageStatus;
import com.njoytrip.domain.member.MemberFixture;
import com.njoytrip.domain.member.Nickname;
import com.njoytrip.domain.trip.Trip;
import com.njoytrip.domain.trip.TripProposal;

import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = "chat.enabled=true")
@Import(NJoyTripTestConfiguration.class)
@Transactional
class ChatApiTest {

	@MockitoBean ChatBot bot;
	@MockitoBean ChatQuestionInterpreter interpreter;

	@Autowired WebApplicationContext context;
	@Autowired MemberRepository members;
	@Autowired TripRepository trips;
	@Autowired ObjectMapper json;
	@Autowired ApplicationEventPublisher events;
	@Autowired ChatMessageWorkRepository work;
	@Autowired EntityManager entityManager;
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
	void onlyOwnerCanReadSavedProposal() throws Exception {
		String planPath = path.substring(0, path.indexOf("/chat/"));
		Long planId = Long.valueOf(planPath.substring(planPath.lastIndexOf('/') + 1));
		var proposal = TripProposal.create(entityManager.getReference(Trip.class, planId), List.of(), List.of(),
			id -> { throw new AssertionError("No attraction expected"); });
		entityManager.persist(proposal);
		String preview = planPath + "/proposals/" + proposal.getId();

		mvc.perform(get(preview).cookie(owner)).andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("PENDING_APPROVAL"));
		mvc.perform(get(preview).cookie(accessCookie(createMember()))).andExpect(status().isNotFound());
		mvc.perform(get(preview)).andExpect(status().isUnauthorized());
	}

	@Test
	void approvalRequiresOwnerAndCsrfAndRejectsStaleRevision() throws Exception {
		String planPath = path.substring(0, path.indexOf("/chat/"));
		Long planId = Long.valueOf(planPath.substring(planPath.lastIndexOf('/') + 1));
		var trip = entityManager.getReference(Trip.class, planId);
		var proposal = TripProposal.create(trip, List.of(), List.of(),
			id -> { throw new AssertionError("No attraction expected"); });
		entityManager.persist(proposal);
		trip.increaseRevision();
		entityManager.flush();
		entityManager.clear();
		String approvalPath = planPath + "/proposals/" + proposal.getId() + "/approval";

		mvc.perform(post(approvalPath).cookie(owner)).andExpect(status().isForbidden());
		mvc.perform(authenticatedPost(approvalPath, accessCookie(createMember()))).andExpect(status().isNotFound());
		mvc.perform(authenticatedPost(approvalPath, owner)).andExpect(status().isConflict());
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

	@Test
	void reconnectReadsSavedRecommendationCards() throws Exception {
		var messagePath = submitQuestion();
		long messageId = Long.parseLong(messagePath.substring(messagePath.lastIndexOf('/') + 1));
		int attempt = work.claim(messageId, 120, 3);
		var card = new ChatRecommendation(42L, "물빛전시관", "속초시", "https://example.com/place.jpg",
			AttractionType.CULTURAL_FACILITY, 38.2, 128.5, "실내에서 전시를 볼 수 있습니다.");
		assertThat(work.completeWithRecommendations(messageId, attempt, "물빛전시관을 추천해요.", List.of(card)))
			.isEqualTo(1);
		entityManager.clear();

		mvc.perform(get(messagePath).cookie(owner)).andExpect(status().isOk())
			.andExpect(jsonPath("$.recommendations[0].attractionId").value(42))
			.andExpect(jsonPath("$.recommendations[0].imageUrl").value("https://example.com/place.jpg"))
			.andExpect(jsonPath("$.recommendations[0].evidence").value("실내에서 전시를 볼 수 있습니다."));
		var stream = mvc.perform(get(messagePath + "/events").cookie(owner).accept(MediaType.TEXT_EVENT_STREAM))
			.andExpect(request().asyncStarted()).andReturn();
		mvc.perform(asyncDispatch(stream)).andExpect(status().isOk())
			.andExpect(result -> assertThat(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
				.contains("event:answer", "recommendations", "물빛전시관"));
	}

	@Test
	void streamsAnswerAndReturnsItOnReconnect() throws Exception {
		String messagePath = submitQuestion();
		String streamPath = messagePath + "/events";
		long messageId = Long.parseLong(messagePath.substring(messagePath.lastIndexOf('/') + 1));
		var subscription = mvc.perform(get(streamPath).cookie(owner).accept(MediaType.TEXT_EVENT_STREAM))
			.andExpect(request().asyncStarted()).andReturn();

		int attempt = work.claim(messageId, 120, 3);
		events.publishEvent(new ChatMessageProgress(messageId, attempt, "경복궁"));
		assertThat(work.complete(messageId, attempt, "경복궁에 가 보세요.")).isEqualTo(1);
		entityManager.clear();
		events.publishEvent(new ChatMessageFinished(messageId, ChatMessageStatus.COMPLETED, "경복궁에 가 보세요."));

		mvc.perform(asyncDispatch(subscription))
			.andExpect(status().isOk())
			.andExpect(content().contentTypeCompatibleWith(MediaType.TEXT_EVENT_STREAM))
			.andExpect(result -> assertThat(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
				.containsPattern("(?s)event:partial.*경복궁.*event:answer.*COMPLETED"));
		var reconnect = mvc.perform(get(streamPath).cookie(owner).accept(MediaType.TEXT_EVENT_STREAM))
			.andExpect(request().asyncStarted()).andReturn();
		mvc.perform(asyncDispatch(reconnect))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("COMPLETED")));
	}

	@Test
	void rejectsStreamWithoutOwnership() throws Exception {
		String streamPath = submitQuestion() + "/events";
		Cookie otherMember = accessCookie(createMember());

		mvc.perform(get(streamPath).accept(MediaType.TEXT_EVENT_STREAM))
			.andExpect(status().isUnauthorized());
		mvc.perform(get(streamPath).cookie(otherMember).accept(MediaType.TEXT_EVENT_STREAM))
			.andExpect(status().isNotFound());
	}

	@Test
	void streamsFinalFailure() throws Exception {
		String messagePath = submitQuestion();
		long messageId = Long.parseLong(messagePath.substring(messagePath.lastIndexOf('/') + 1));
		var subscription = mvc.perform(get(messagePath + "/events").cookie(owner).accept(MediaType.TEXT_EVENT_STREAM))
			.andExpect(request().asyncStarted()).andReturn();

		int attempt = work.claim(messageId, 120, 3);
		assertThat(work.recordFailure(messageId, attempt, ChatMessageStatus.FAILED, 0)).isEqualTo(1);
		events.publishEvent(new ChatMessageFinished(messageId, ChatMessageStatus.FAILED, null));

		mvc.perform(asyncDispatch(subscription))
			.andExpect(status().isOk())
			.andExpect(content().string(containsString("FAILED")));
	}

	private String submitQuestion() throws Exception {
		return mvc.perform(authenticatedPost(owner)
				.contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"추천해 줘\"}"))
			.andExpect(status().isAccepted())
			.andReturn().getResponse().getHeader("Location");
	}

	private MockHttpServletRequestBuilder authenticatedPost(Cookie accessCookie) throws Exception {
		return authenticatedPost(path, accessCookie);
	}

	private MockHttpServletRequestBuilder authenticatedPost(String target, Cookie accessCookie) throws Exception {
		var response = mvc.perform(get("/api/auth/csrf")).andExpect(status().isOk()).andReturn().getResponse();
		var csrf = json.readTree(response.getContentAsString());
		return post(target).cookie(accessCookie, response.getCookie("XSRF-TOKEN"))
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
