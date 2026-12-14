package com.njoytrip.adapter.webapi.trip;

import com.njoytrip.application.auth.TokenClaims;
import com.njoytrip.application.auth.provider.TokenFinder;
import com.njoytrip.application.member.MemberQueryService;
import com.njoytrip.application.trip.provider.TripCreator;
import com.njoytrip.application.trip.required.TripRepository;
import com.njoytrip.domain.member.Member;
import com.njoytrip.domain.member.enums.MemberRole;
import com.njoytrip.domain.trip.Trip;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class TripApiTest {

    @Autowired
    private WebApplicationContext context;

    @MockitoBean
    private TokenFinder tokenFinder;

    @MockitoBean
    private MemberQueryService memberFinder;

    @MockitoBean
    private TripCreator tripCreator;

    @Autowired
    private TripRepository tripRepository;

    @Test
    void createsTripForAuthenticatedMember() throws Exception {
        Long memberId = 7L;
        LocalDate startDate = LocalDate.of(2026, 12, 19);
        LocalDate endDate = LocalDate.of(2026, 12, 21);

        Cookie accessToken = authenticateMember(memberId);

        Trip savedTrip = mock(Trip.class);
        given(savedTrip.getId()).willReturn(42L);
        given(tripCreator.create(memberId, "부산 여행", startDate, endDate))
                .willReturn(savedTrip);

        MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build()
                .perform(post("/api/trips/plans")
                        .with(csrf())
                        .cookie(accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                    {
                        "title": "부산 여행",
                        "startDate": "2026-12-19",
                        "endDate": "2026-12-21"
                    }
                    """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(42));

        then(tripCreator).should().create(memberId, "부산 여행", startDate, endDate);
    }
    @Test
    void rejectsTripCreationWithoutAccessToken() throws Exception {
        MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build()
                .perform(post("/api/trips/plans")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                {"title": "부산 여행"}
                """))
                .andExpect(status().isUnauthorized());

        then(tripCreator).shouldHaveNoInteractions();
    }

    @Test
    @Transactional
    void findsTripPlanOwnedByAuthenticatedMember() throws Exception {
        Long memberId = 7L;
        Cookie accessToken = authenticateMember(memberId);
        Trip trip = tripRepository.save(Trip.create(memberId, "부산 여행",
                LocalDate.of(2026, 12, 19), LocalDate.of(2026, 12, 21)));

        MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build()
                .perform(get("/api/trips/plans/{planId}", trip.getId()).cookie(accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(trip.getId().intValue()))
                .andExpect(jsonPath("$.title").value("부산 여행"))
                .andExpect(jsonPath("$.startDate").value("2026-12-19"))
                .andExpect(jsonPath("$.endDate").value("2026-12-21"));
    }

    @Test
    @Transactional
    void returnsNotFoundForMissingTripPlanAndAnotherMembersTripPlan() throws Exception {
        Cookie accessToken = authenticateMember(7L);
        Trip otherMembersTrip = tripRepository.save(Trip.create(9L, "제주 여행", null, null));

        var mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        mockMvc.perform(get("/api/trips/plans/{planId}", otherMembersTrip.getId()).cookie(accessToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TRIP001"));
        mockMvc.perform(get("/api/trips/plans/{planId}", Long.MAX_VALUE).cookie(accessToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TRIP001"));
    }

    @Test
    @Transactional
    void listsOnlyTripPlansOwnedByAuthenticatedMember() throws Exception {
        Long memberId = 7L;
        Cookie accessToken = authenticateMember(memberId);
        Trip trip = tripRepository.save(Trip.create(memberId, "부산 여행", null, null));
        tripRepository.save(Trip.create(9L, "제주 여행", null, null));

        MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build()
                .perform(get("/api/trips/plans").cookie(accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(trip.getId().intValue()))
                .andExpect(jsonPath("$[0].title").value("부산 여행"));
    }

    @Test
    @Transactional
    void returnsEmptyListWhenAuthenticatedMemberHasNoTripPlans() throws Exception {
        Cookie accessToken = authenticateMember(7L);
        tripRepository.save(Trip.create(9L, "제주 여행", null, null));

        MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build()
                .perform(get("/api/trips/plans").cookie(accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void rejectsTripPlanReadsWithoutAccessToken() throws Exception {
        var mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        mockMvc.perform(get("/api/trips/plans/{planId}", 42L))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/trips/plans"))
                .andExpect(status().isUnauthorized());
    }

    private Cookie authenticateMember(Long memberId) {
        given(tokenFinder.verifyAccessToken("valid"))
                .willReturn(new TokenClaims(
                        UUID.randomUUID(), memberId, UUID.randomUUID(), Instant.now().plusSeconds(60)
                ));

        Member member = mock(Member.class);
        given(memberFinder.findById(memberId)).willReturn(member);
        given(member.isActive()).willReturn(true);
        given(member.getRole()).willReturn(MemberRole.USER);

        return new Cookie("accessToken", "valid");
    }
}
