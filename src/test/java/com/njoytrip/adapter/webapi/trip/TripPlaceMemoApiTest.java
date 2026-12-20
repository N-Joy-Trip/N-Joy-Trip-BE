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
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.time.Instant;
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
class TripPlaceMemoApiTest {
    private static final String MEMO = "/api/trips/plans/{planId}/places/{placeId}/memo";
    private static final Cookie TOKEN = new Cookie("accessToken", "valid");

    @Autowired WebApplicationContext context;
    @Autowired TripRepository trips;
    @Autowired TripPlaceRepository places;
    @Autowired EntityManager em;
    @MockitoBean TokenFinder tokenFinder;
    @MockitoBean MemberQueryService memberFinder;

    private MockMvc mvc;
    private Trip trip;
    private TripPlace place;

    @BeforeEach
    void setUp() {
        mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        given(tokenFinder.verifyAccessToken("valid")).willReturn(
                new TokenClaims(UUID.randomUUID(), 7L, UUID.randomUUID(), Instant.now().plusSeconds(60)));
        Member member = mock(Member.class);
        given(memberFinder.findById(7L)).willReturn(member);
        given(member.isActive()).willReturn(true);
        given(member.getRole()).willReturn(MemberRole.USER);
        trip = trips.save(Trip.create(7L, "서울", null, null));
        Attraction attraction = Attraction.create(null, "경복궁", null, null, AttractionType.TOURIST_SPOT,
                new Coordinate(37.5, 127.0), "서울", new OperatingInfo(null, null, null, null));
        em.persist(attraction);
        place = places.save(TripPlace.create(trip, attraction, 1));
    }

    @Test
    void createsEmptyMemoUpdatesReadsAndDeletesIt() throws Exception {
        write(HttpMethod.POST, "{\"memo\":\"\"}").andExpect(status().isCreated()).andExpect(content().string(""));
        assertSavedMemo("");

        write(HttpMethod.PATCH, "{\"memo\":\"입장 시간 확인\"}")
                .andExpect(status().isNoContent()).andExpect(content().string(""));
        assertSavedMemo("입장 시간 확인");

        mvc.perform(delete(MEMO, trip.getId(), place.getId()).cookie(TOKEN).with(csrf()))
                .andExpect(status().isNoContent()).andExpect(content().string(""));
        em.flush();
        em.clear();
        assertThat(em.find(TripPlace.class, place.getId()).getMemo()).isNull();
        mvc.perform(get(MEMO, trip.getId(), place.getId()).cookie(TOKEN))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("DT007"));
    }

    @Test
    void cannotOverwriteEmptyMemoWithPost() throws Exception {
        place.createMemo("");
        write(HttpMethod.POST, "{\"memo\":\"새 메모\"}")
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DT005"));
        assertSavedMemo("");
    }

    @ParameterizedTest
    @ValueSource(strings = {"GET", "PATCH", "DELETE"})
    void missingMemoReturnsNotFound(String method) throws Exception {
        perform(method, trip.getId(), TOKEN)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("DT007"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"POST", "PATCH"})
    void rejectsOmittedNullAndOversizedContent(String method) throws Exception {
        if (method.equals("PATCH")) {
            place.createMemo("기존 메모");
        }
        for (String body : new String[]{"{}", "{\"memo\":null}", "{\"memo\":\"" + "가".repeat(2001) + "\"}"}) {
            write(HttpMethod.valueOf(method), body).andExpect(status().isBadRequest());
        }
        assertThat(place.getMemo()).isEqualTo(method.equals("PATCH") ? "기존 메모" : null);
    }

    @ParameterizedTest
    @ValueSource(strings = {"GET", "POST", "PATCH", "DELETE"})
    void requiresAuthentication(String method) throws Exception {
        perform(method, trip.getId(), null).andExpect(status().isUnauthorized());
    }

    @ParameterizedTest
    @ValueSource(strings = {"GET", "POST", "PATCH", "DELETE"})
    void rejectsOtherMembersAndMismatchedPlanIds(String method) throws Exception {
        Trip other = trips.save(Trip.create(9L, "다른 회원", null, null));
        Trip anotherPlan = trips.save(Trip.create(7L, "다른 일정", null, null));
        place = places.save(TripPlace.create(other, place.getAttraction(), 1));
        place.createMemo("개인 메모");
        perform(method, other.getId(), TOKEN)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("TRIP001"));
        perform(method, anotherPlan.getId(), TOKEN)
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("TRIP002"));
    }

    private ResultActions perform(String method, Long planId, Cookie token) throws Exception {
        var builder = request(HttpMethod.valueOf(method), MEMO, planId, place.getId()).with(csrf());
        if (token != null) {
            builder.cookie(token);
        }
        if (method.equals("POST") || method.equals("PATCH")) {
            builder.contentType(MediaType.APPLICATION_JSON).content("{\"memo\":\"메모\"}");
        }
        return mvc.perform(builder);
    }

    private ResultActions write(HttpMethod method, String body) throws Exception {
        return mvc.perform(request(method, MEMO, trip.getId(), place.getId()).cookie(TOKEN).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private void assertSavedMemo(String expected) throws Exception {
        em.flush();
        em.clear();
        mvc.perform(get(MEMO, trip.getId(), place.getId()).cookie(TOKEN))
                .andExpect(status().isOk()).andExpect(jsonPath("$.memo").value(expected));
    }
}
