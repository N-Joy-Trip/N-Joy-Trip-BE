package com.njoytrip.adapter.webapi.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.BDDMockito.willAnswer;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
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
import com.njoytrip.application.chat.ChatContext;
import com.njoytrip.application.chat.ChatIntent;
import com.njoytrip.application.chat.ChatWorker;
import com.njoytrip.application.chat.InterpretedQuestion;
import com.njoytrip.application.chat.required.ChatMessageWorkRepository;
import com.njoytrip.application.member.required.MemberRepository;
import com.njoytrip.application.trip.required.TripRepository;
import com.njoytrip.application.chat.required.ChatBot;
import com.njoytrip.application.chat.required.ChatQuestionInterpreter;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.Coordinate;
import com.njoytrip.domain.attraction.OperatingInfo;
import com.njoytrip.domain.attraction.enums.AttractionType;
import com.njoytrip.domain.chat.ChatRecommendation;
import com.njoytrip.domain.chat.enums.ChatMessageStatus;
import com.njoytrip.domain.member.MemberFixture;
import com.njoytrip.domain.member.Nickname;
import com.njoytrip.domain.trip.Trip;
import com.njoytrip.domain.trip.TripProposal;
import com.njoytrip.domain.trip.TripProposalPlace.Visit;
import com.njoytrip.domain.trip.TripPlace;

import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import tools.jackson.databind.ObjectMapper;

@SpringBootTest(properties = "chat.enabled=true")
@Import(NJoyTripTestConfiguration.class)
@Transactional
class ChatApiTest {

	@MockitoBean ChatBot bot;
	@MockitoBean ChatQuestionInterpreter interpreter;
	@MockitoBean(name = "chatAnswerExecutor") ThreadPoolTaskExecutor answerExecutor;
	@Autowired ChatWorker worker;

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
	void returnsTheExactMemoSavedByTheMemoApiWithoutSendingItToTheAnswerModel() throws Exception {
		String tripPath = path.substring(0, path.indexOf("/chat/"));
		long planId = Long.parseLong(tripPath.substring(tripPath.lastIndexOf('/') + 1));
		var trip = entityManager.find(Trip.class, planId);
		var day = LocalDate.of(2026, 12, 23);
		trip.update("대구 여행", day, day.plusDays(1));
		var attraction = Attraction.create(null, "대구 대표 도시숲", null, null, AttractionType.TOURIST_SPOT,
			new Coordinate(35.8, 128.5), "대구", new OperatingInfo(null, null, null, null));
		entityManager.persist(attraction);
		var place = TripPlace.create(trip, attraction, 1);
		place.move(day, 1);
		entityManager.persist(place);
		var memoPath = tripPath + "/places/" + place.getId() + "/memo";
		var created = "  커피 사고 산책하기\n입구에서 만나기  ";
		var updated = "  산책 뒤 카페 방문\n17시에 출발  ";
		var seenContexts = new ArrayList<ChatContext>();
		given(interpreter.interpret(any())).willAnswer(invocation -> {
			seenContexts.add(invocation.getArgument(0));
			return new InterpretedQuestion(ChatIntent.VISIT_MEMO, "도시 숲", null, null, 1, false,
				List.of(), List.of(), false, null);
		});
		willAnswer(invocation -> {
			invocation.<Runnable>getArgument(0).run();
			return null;
		}).given(answerExecutor).execute(any(Runnable.class));

		mvc.perform(authenticatedPost(memoPath, owner).contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(Map.of("memo", created))))
			.andExpect(status().isCreated());
		assertMemoThroughChat(created);

		mvc.perform(withAuthenticationAndCsrf(patch(memoPath), owner).contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(Map.of("memo", updated))))
			.andExpect(status().isNoContent());
		assertMemoThroughChat(updated);

		assertThat(seenContexts).hasSize(2);
		assertThat(seenContexts.getLast().history()).singleElement()
			.satisfies(turn -> assertThat(turn.answer()).contains("대구 대표 도시숲", "메모를 확인했어요.").doesNotContain(created));
		then(bot).shouldHaveNoInteractions();
	}

	@Test
	void answersDayPlansAndNextVisitsFromTheSavedOrderAndMemos() throws Exception {
		String tripPath = path.substring(0, path.indexOf("/chat/"));
		var trip = entityManager.find(Trip.class, Long.parseLong(tripPath.substring(tripPath.lastIndexOf('/') + 1)));
		var day = LocalDate.of(2026, 12, 23);
		trip.update("대구 여행", day, day.plusDays(1));
		saveVisit(trip, day, 2, "백련사", "산책 후 차 마시기");
		saveVisit(trip, day, 1, "대구 대표 도시숲", "커피 한 잔 사서 한 바퀴 돌기");
		saveVisit(trip, day.plusDays(1), 1, "전망대", "노을 사진 찍기");

		var seenContexts = new ArrayList<ChatContext>();
		given(interpreter.interpret(any())).willAnswer(call -> {
			ChatContext context = call.getArgument(0);
			seenContexts.add(context);
			var intent = switch (context.question()) {
				case "day1 장소별 메모 확인해줘", "2번째 방문지의 메모만 보여줘" -> ChatIntent.VISIT_MEMO;
				case "Day1 도시숲 다음에 어디로 가?", "그다음은?" -> ChatIntent.NEXT_VISIT;
				default -> ChatIntent.ITINERARY_INFO;
			};
			String reference = context.question().contains("도시숲") ? "도시숲" : null;
			boolean refersToPreviousOrder = context.question().startsWith("2번째");
			return new InterpretedQuestion(intent, reference, null, null, refersToPreviousOrder ? null : 1, false,
				List.of(), List.of(), false, null, null, List.of(), null, refersToPreviousOrder ? 2 : null);
		});
		willAnswer(call -> {
			call.<Runnable>getArgument(0).run();
			return null;
		}).given(answerExecutor).execute(any(Runnable.class));

		var dayAnswer = "대구 여행\nDay 1 (2026-12-23)\n1. 대구 대표 도시숲\n   메모: 커피 한 잔 사서 한 바퀴 돌기"
			+ "\n2. 백련사\n   메모: 산책 후 차 마시기";
		assertItineraryThroughChat("day1에서 내가 할게 뭐였지?", dayAnswer);
		assertItineraryThroughChat("day1 장소별 메모 확인해줘", dayAnswer);
		assertItineraryThroughChat("2번째 방문지의 메모만 보여줘", "산책 후 차 마시기");
		assertThat(seenContexts.getLast().previousReply().reference().places()).extracting(place -> place.name())
			.containsExactly("대구 대표 도시숲", "백련사");
		assertItineraryThroughChat("Day1 도시숲 다음에 어디로 가?", "다음 방문은 Day1 2번째 백련사입니다.\n메모: 산책 후 차 마시기");
		assertItineraryThroughChat("그다음은?", "다음 방문은 Day2 1번째 전망대입니다.\n메모: 노을 사진 찍기");
		assertThat(seenContexts.getLast().history().getLast().answer())
			.isEqualTo("다음 방문은 Day1 2번째 백련사입니다.");
		then(bot).shouldHaveNoInteractions();
	}

	@Test
	void readsAnAppliedMoveWithoutCreatingAnotherProposalForAPastTenseQuestion() throws Exception {
		String tripPath = path.substring(0, path.indexOf("/chat/"));
		var trip = entityManager.find(Trip.class, Long.parseLong(tripPath.substring(tripPath.lastIndexOf('/') + 1)));
		var first = LocalDate.of(2026, 12, 23);
		trip.update("대구 여행", first, first.plusDays(3));
		var attraction = Attraction.create(null, "백련사(대구)", null, null, AttractionType.TOURIST_SPOT,
			new Coordinate(35.8, 128.5), "대구", new OperatingInfo(null, null, null, null));
		entityManager.persist(attraction);
		var place = TripPlace.create(trip, attraction, 1);
		place.move(first.plusDays(2), 1);
		entityManager.persist(place);
		var before = new Visit(place.getId(), attraction.getId(), attraction.getName(), first.plusDays(1),
			null, null, 1, null, null);
		var after = new Visit(place.getId(), attraction.getId(), attraction.getName(), first.plusDays(2),
			null, null, 1, null, null);
		var applied = TripProposal.create(trip, List.of(before), List.of(after), id -> attraction);
		applied.apply(LocalDateTime.of(2026, 12, 23, 11, 54), 1, null);
		entityManager.persist(applied);
		var pending = new Visit(place.getId(), attraction.getId(), attraction.getName(), first.plusDays(3),
			null, null, 1, null, null);
		entityManager.persist(TripProposal.create(trip, List.of(after), List.of(pending), id -> attraction));

		given(interpreter.interpret(any())).willReturn(new InterpretedQuestion(ChatIntent.MODIFY_ITINERARY, null,
			null, null, null, false, List.of(), List.of(), false, null, null, List.of(),
			new InterpretedQuestion.MoveRequest(2, "백련사", null, 1)));
		willAnswer(call -> {
			call.<Runnable>getArgument(0).run();
			return null;
		}).given(answerExecutor).execute(any(Runnable.class));

		assertItineraryThroughChat("백련사 어디에서 어디로 옮겼지?",
			"최근 반영한 일정 변경 (2026-12-23 11:54)\n- 백련사(대구) 이동 · 2026-12-24 1번째 → 2026-12-25 1번째");
		then(bot).shouldHaveNoInteractions();
	}

	private void saveVisit(Trip trip, LocalDate day, int order, String name, String memo) {
		var attraction = Attraction.create(null, name, null, null, AttractionType.TOURIST_SPOT,
			new Coordinate(35.8, 128.5), "대구", new OperatingInfo(null, null, null, null));
		entityManager.persist(attraction);
		var visit = TripPlace.create(trip, attraction, order);
		visit.move(day, order);
		visit.createMemo(memo);
		entityManager.persist(visit);
	}

	private void assertMemoThroughChat(String expected) throws Exception {
		assertItineraryThroughChat("Day1의 도시 숲 메모를 확인해줘", expected);
	}

	private void assertItineraryThroughChat(String question, String expected) throws Exception {
		var response = mvc.perform(authenticatedPost(owner).contentType(MediaType.APPLICATION_JSON)
				.content(json.writeValueAsString(Map.of("message", question))))
			.andExpect(status().isAccepted()).andReturn().getResponse();

		entityManager.flush();
		entityManager.clear();
		ReflectionTestUtils.invokeMethod(worker, "processDueMessages");
		entityManager.clear();

		mvc.perform(get(response.getHeader("Location")).cookie(owner))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("COMPLETED"))
			.andExpect(jsonPath("$.answer").value(expected));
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
		assertThat(work.completeWithRecommendations(messageId, attempt, "추천 장소를 골랐어요.", List.of(card)))
			.isEqualTo(1);
		entityManager.clear();
		assertThat(work.findById(messageId).orElseThrow().getAnswerForContext()).contains("추천 장소: 물빛전시관");

		mvc.perform(get(messagePath).cookie(owner)).andExpect(status().isOk())
			.andExpect(jsonPath("$.answer").value("추천 장소를 골랐어요."))
			.andExpect(jsonPath("$.recommendations[0].attractionId").value(42))
			.andExpect(jsonPath("$.recommendations[0].imageUrl").value("https://example.com/place.jpg"))
			.andExpect(jsonPath("$.recommendations[0].summary").value("실내에서 전시를 볼 수 있습니다."));
		var stream = mvc.perform(get(messagePath + "/events").cookie(owner).accept(MediaType.TEXT_EVENT_STREAM))
			.andExpect(request().asyncStarted()).andReturn();
		mvc.perform(asyncDispatch(stream)).andExpect(status().isOk())
			.andExpect(result -> assertThat(result.getResponse().getContentAsString(StandardCharsets.UTF_8))
				.contains("event:answer", "recommendations", "물빛전시관", "summary"));
	}

	@Test
	void readsRecommendationCardsStoredWithTheOldEvidenceField() {
		var card = json.readValue("""
			{"attractionId":42,"name":"전시관","address":"속초시","imageUrl":null,
			 "type":"CULTURAL_FACILITY","latitude":38.2,"longitude":128.5,"evidence":"이전 소개 문구"}
			""", ChatRecommendation.class);

		assertThat(card.name()).isEqualTo("전시관");
		assertThat(card.summary()).isNull();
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
		return withAuthenticationAndCsrf(post(target), accessCookie);
	}

	private MockHttpServletRequestBuilder withAuthenticationAndCsrf(MockHttpServletRequestBuilder request,
		Cookie accessCookie) throws Exception {
		var response = mvc.perform(get("/api/auth/csrf")).andExpect(status().isOk()).andReturn().getResponse();
		var csrf = json.readTree(response.getContentAsString());
		return request.cookie(accessCookie, response.getCookie("XSRF-TOKEN"))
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
