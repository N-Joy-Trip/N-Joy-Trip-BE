package com.njoytrip.adapter.webapi.trip;

import com.njoytrip.application.auth.TokenClaims;
import com.njoytrip.application.auth.provider.TokenFinder;
import com.njoytrip.application.member.MemberQueryService;
import com.njoytrip.application.trip.required.TripPlaceRepository;
import com.njoytrip.application.trip.required.TripRepository;
import com.njoytrip.domain.attraction.Attraction;
import com.njoytrip.domain.attraction.Coordinate;
import com.njoytrip.domain.attraction.OperatingInfo;
import com.njoytrip.domain.attraction.enums.AttractionType;
import com.njoytrip.domain.member.Member;
import com.njoytrip.domain.member.enums.MemberRole;
import com.njoytrip.domain.trip.Trip;
import com.njoytrip.domain.trip.TripPlace;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@Transactional
class TripPlaceApiTest {
    private static final LocalDate DAY = LocalDate.of(2027, 1, 2);
    private static final String PLACES = "/api/trips/plans/{planId}/places";
    private static final Cookie TOKEN = new Cookie("accessToken", "valid");

    @Autowired WebApplicationContext context;
    @Autowired TripRepository trips;
    @Autowired TripPlaceRepository places;
    @Autowired EntityManager em;
    @MockitoBean TokenFinder tokenFinder;
    @MockitoBean MemberQueryService memberFinder;

    private MockMvc mvc;
    private Trip trip;
    private Attraction attraction;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        given(tokenFinder.verifyAccessToken("valid")).willReturn(
                new TokenClaims(UUID.randomUUID(), 7L, UUID.randomUUID(), Instant.now().plusSeconds(60)));
        Member member = mock(Member.class);
        given(memberFinder.findById(7L)).willReturn(member);
        given(member.isActive()).willReturn(true);
        given(member.getRole()).willReturn(MemberRole.USER);
        trip = trips.save(Trip.create(7L, "서울", DAY, DAY.plusDays(2)));
        attraction = Attraction.create(null, "경복궁", null, null, AttractionType.TOURIST_SPOT,
                new Coordinate(37.5, 127.0), "서울", new OperatingInfo(null, null, null, null));
        em.persist(attraction);
    }

    @Test
    void addsRepeatedVisitsToUndatedGroupAndReturnsEachVisitId() throws Exception {
        Trip undated = trips.save(Trip.create(7L, "미정", null, null));
        for (int order = 1; order <= 2; order++) {
            ResultActions result = add(undated.getId(), attraction.getId()).andExpect(status().isCreated());
            em.flush();
            em.clear();
            var saved = places.findAllByTripIdAndVisitDateOrderByVisitOrderAsc(undated.getId(), null);
            assertThat(saved).hasSize(order);
            TripPlace last = saved.getLast();
            assertThat(last.getVisitOrder()).isEqualTo(order);
            assertThat(last.getAttraction().getId()).isEqualTo(attraction.getId());
            result.andExpect(jsonPath("$.id").value(last.getId()));
        }
    }

    @Test
    void listsDatedAndUndatedVisitsWithTheirPlaceIds() throws Exception {
        TripPlace undated = places.save(TripPlace.create(trip, attraction, 1));
        TripPlace dated = TripPlace.create(trip, attraction, 1);
        dated.move(DAY, 1);
        dated.createMemo("오전 방문");
        places.save(dated);
        em.flush();
        em.clear();

        mvc.perform(get(PLACES, trip.getId()).cookie(TOKEN))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].id").value(dated.getId()))
                .andExpect(jsonPath("$[0].visitDate").value(DAY.toString()))
                .andExpect(jsonPath("$[0].memo").value("오전 방문"))
                .andExpect(jsonPath("$[0].attraction.attractionId").value(attraction.getId()))
                .andExpect(jsonPath("$[1].id").value(undated.getId()))
                .andExpect(jsonPath("$[1].visitDate").doesNotExist());
    }

    @Test
    void deletesOnlySpecifiedVisitAndClosesGap() throws Exception {
        TripPlace first = visit(null, 1);
        TripPlace middle = visit(null, 2);
        TripPlace last = visit(null, 3);
        TripPlace dated = visit(DAY, 1);
        remove(trip.getId(), middle.getId()).andExpect(status().isNoContent()).andExpect(content().string(""));
        assertGroup(null, first, last);
        assertGroup(DAY, dated);
        assertThat(em.find(TripPlace.class, middle.getId())).isNull();
        assertThat(em.find(Attraction.class, attraction.getId())).isNotNull();
    }

    @Test
    void deletingPlanRemovesVisitsButKeepsAttraction() throws Exception {
        TripPlace place = visit(null, 1);
        mvc.perform(delete("/api/trips/plans/{planId}", trip.getId()).cookie(TOKEN).with(csrf()))
                .andExpect(status().isNoContent());
        em.flush();
        em.clear();
        assertThat(em.find(TripPlace.class, place.getId())).isNull();
        assertThat(em.find(Attraction.class, attraction.getId())).isNotNull();
    }

    @Test
    void omittedAnchorAppendsToEnd() throws Exception {
        TripPlace first = visit(null, 1);
        TripPlace second = visit(null, 2);
        mvc.perform(patch(PLACES + "/order", trip.getId()).cookie(TOKEN).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"placeId\":" + first.getId() + ",\"visitDate\":null}"))
                .andExpect(status().isNoContent());
        assertGroup(null, second, first);
    }

    @Test
    void movesBeforeAnotherVisitAndAppendsWithinSameDay() throws Exception {
        TripPlace first = visit(DAY, 1);
        TripPlace second = visit(DAY, 2);
        TripPlace third = visit(DAY, 3);
        move(trip.getId(), third.getId(), DAY, first.getId())
                .andExpect(status().isNoContent()).andExpect(content().string(""));
        assertGroup(DAY, third, first, second);
        move(trip.getId(), third.getId(), DAY, null).andExpect(status().isNoContent());
        assertGroup(DAY, first, second, third);
    }

    @Test
    void movesAcrossDaysAndBackToUndatedGroup() throws Exception {
        TripPlace first = visit(null, 1);
        TripPlace second = visit(null, 2);
        TripPlace dated = visit(DAY, 1);
        LocalDate lastDay = DAY.plusDays(2);
        move(trip.getId(), first.getId(), DAY, dated.getId()).andExpect(status().isNoContent());
        assertGroup(null, second);
        assertGroup(DAY, first, dated);
        move(trip.getId(), first.getId(), lastDay, null).andExpect(status().isNoContent());
        assertGroup(DAY, dated);
        assertGroup(lastDay, first);
        move(trip.getId(), first.getId(), null, null).andExpect(status().isNoContent());
        assertGroup(null, second, first);
        assertGroup(lastDay);
    }

    @Test
    void shorteningThenClearingDatesPreservesVisitsInOriginalOrder() throws Exception {
        TripPlace pending = visit(null, 1);
        TripPlace later = visit(DAY.plusDays(2), 1);
        TripPlace early = visit(DAY, 1);
        TripPlace earlySecond = visit(DAY, 2);
        TripPlace kept = visit(DAY.plusDays(1), 1);
        changeDates("\"2027-01-03\"");
        assertGroup(null, pending, early, earlySecond, later);
        assertGroup(DAY.plusDays(1), kept);
        changeDates("null");
        assertGroup(null, pending, early, earlySecond, later, kept);
    }

    @Test
    void rejectsMovingOutsideTripWithoutChangingTheGroup() throws Exception {
        TripPlace place = visit(null, 1);
        move(trip.getId(), place.getId(), DAY.minusDays(1), null)
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("DT004"));
        assertGroup(null, place);
    }

    @Test
    void rejectsSelfAndWrongGroupAsDestination() throws Exception {
        TripPlace place = visit(null, 1);
        TripPlace other = visit(DAY, 1);
        for (Long anchor : new Long[]{place.getId(), other.getId()}) {
            move(trip.getId(), place.getId(), null, anchor)
                    .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("TRIP003"));
        }
        assertGroup(null, place);
        assertGroup(DAY, other);
    }

    @Test
    void cannotUseVisitFromDifferentPlanEvenForSameMember() throws Exception {
        Trip other = trips.save(Trip.create(7L, "다른 일정", null, null));
        Long foreign = places.save(TripPlace.create(other, attraction, 1)).getId();
        TripPlace own = visit(null, 1);
        remove(trip.getId(), foreign).andExpect(status().isNotFound());
        move(trip.getId(), foreign, null, null).andExpect(status().isNotFound());
        move(trip.getId(), own.getId(), null, foreign).andExpect(status().isNotFound());
        assertGroup(null, own);
        assertThat(em.find(TripPlace.class, foreign)).isNotNull();
    }

    @Test
    void rejectsOtherMembersPlansAndMissingPlans() throws Exception {
        Trip other = trips.save(Trip.create(9L, "다른 회원", null, null));
        mvc.perform(get(PLACES, other.getId()).cookie(TOKEN)).andExpect(status().isNotFound());
        Long id = places.save(TripPlace.create(other, attraction, 1)).getId();
        for (Long planId : new Long[]{other.getId(), Long.MAX_VALUE}) {
            add(planId, attraction.getId()).andExpect(status().isNotFound());
            remove(planId, id).andExpect(status().isNotFound());
            move(planId, id, null, null).andExpect(status().isNotFound());
        }
    }

    @Test
    void rejectsMissingAttractionAndMissingVisit() throws Exception {
        add(trip.getId(), Long.MAX_VALUE).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("A001"));
        remove(trip.getId(), Long.MAX_VALUE).andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TRIP002"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"attractionId\":0}", "{\"attractionId\":-1}"})
    void rejectsInvalidAddRequest(String body) throws Exception {
        mvc.perform(post(PLACES, trip.getId()).cookie(TOKEN).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
    }

    @ParameterizedTest
    @ValueSource(strings = {"{\"placeId\":1}", "{\"visitDate\":null}",
            "{\"placeId\":0,\"visitDate\":null}", "{\"placeId\":1,\"visitDate\":null,\"beforePlaceId\":-1}"})
    void rejectsInvalidMoveRequest(String body) throws Exception {
        mvc.perform(patch(PLACES + "/order", trip.getId()).cookie(TOKEN).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body)).andExpect(status().isBadRequest());
    }

    @Test
    void requiresAuthenticationForAllPlaceChanges() throws Exception {
        mvc.perform(post(PLACES, trip.getId()).with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(delete(PLACES + "/1", trip.getId()).with(csrf())).andExpect(status().isUnauthorized());
        mvc.perform(patch(PLACES + "/order", trip.getId()).with(csrf())).andExpect(status().isUnauthorized());
    }

    private TripPlace visit(LocalDate date, int order) {
        TripPlace place = TripPlace.create(trip, attraction, order);
        place.move(date, order);
        return places.save(place);
    }

    private void assertGroup(LocalDate date, TripPlace... expected) {
        em.flush();
        em.clear();
        var actual = places.findAllByTripIdAndVisitDateOrderByVisitOrderAsc(trip.getId(), date);
        assertThat(actual).extracting(TripPlace::getId)
                .containsExactlyElementsOf(java.util.Arrays.stream(expected).map(TripPlace::getId).toList());
        for (int i = 0; i < actual.size(); i++) {
            assertThat(actual.get(i).getVisitOrder()).isEqualTo(i + 1);
        }
    }

    private ResultActions add(Long planId, Long attractionId) throws Exception {
        return mvc.perform(post(PLACES, planId).cookie(TOKEN).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"attractionId\":" + attractionId + "}"));
    }

    private ResultActions remove(Long planId, Long placeId) throws Exception {
        return mvc.perform(delete(PLACES + "/{placeId}", planId, placeId).cookie(TOKEN).with(csrf()));
    }

    private ResultActions move(Long planId, Long placeId, LocalDate date, Long beforeId) throws Exception {
        String body = """
                {"placeId":%d,"visitDate":%s,"beforePlaceId":%s}
                """.formatted(placeId, date == null ? "null" : "\"" + date + "\"", beforeId);
        return mvc.perform(patch(PLACES + "/order", planId).cookie(TOKEN).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private void changeDates(String date) throws Exception {
        mvc.perform(patch("/api/trips/plans/{planId}", trip.getId()).cookie(TOKEN).with(csrf())
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"title\":\"서울\",\"startDate\":" + date + ",\"endDate\":" + date + "}"))
                .andExpect(status().isNoContent());
    }
}
