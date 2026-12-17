package com.njoytrip.adapter.webapi.trip;

import com.njoytrip.application.auth.TokenClaims;
import com.njoytrip.application.auth.provider.TokenFinder;
import com.njoytrip.application.member.MemberQueryService;
import com.njoytrip.application.trip.required.TripRepository;
import com.njoytrip.domain.member.Member;
import com.njoytrip.domain.member.enums.MemberRole;
import com.njoytrip.domain.trip.Trip;
import jakarta.persistence.EntityManager;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
class TripApiTest {

    private static final LocalDate START_DATE = LocalDate.of(2026, 12, 19);
    private static final LocalDate END_DATE = LocalDate.of(2026, 12, 21);

    @Autowired
    private WebApplicationContext context;

    @MockitoBean
    private TokenFinder tokenFinder;

    @MockitoBean
    private MemberQueryService memberFinder;

    @Autowired
    private TripRepository tripRepository;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private EntityManager entityManager;

    @Test
    @Transactional
    void createsTripForAuthenticatedMember() throws Exception {
        Cookie accessToken = authenticateMember(7L);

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
                .andExpect(jsonPath("$.id").isNumber());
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
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(trip.getId().intValue()))
                .andExpect(jsonPath("$.content[0].title").value("부산 여행"))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.totalPages").value(1));
    }

    @Test
    @Transactional
    void returnsEmptyListWhenAuthenticatedMemberHasNoTripPlans() throws Exception {
        Cookie accessToken = authenticateMember(7L);
        tripRepository.save(Trip.create(9L, "제주 여행", null, null));

        MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build()
                .perform(get("/api/trips/plans").cookie(accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.content").isEmpty())
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(20))
                .andExpect(jsonPath("$.totalElements").value(0))
                .andExpect(jsonPath("$.totalPages").value(0));
    }

    @Test
    @Transactional
    void pagesTripPlansByCreationTimeAndIdDescending() throws Exception {
        Long memberId = 7L;
        Cookie accessToken = authenticateMember(memberId);
        LocalDateTime recentCreation = LocalDateTime.of(2026, 12, 15, 12, 0);
        Trip recentTrip = tripRepository.save(Trip.create(memberId, "부산 여행", null, null));
        Trip recentTripWithHigherId = tripRepository.save(Trip.create(memberId, "서울 여행", null, null));
        Trip olderTrip = tripRepository.save(Trip.create(memberId, "경주 여행", null, null));
        tripRepository.save(Trip.create(9L, "제주 여행", null, null));

        // Fix the timestamps so both sort keys are tested independently of insert order.
        setCreatedAt(recentTrip, recentCreation);
        setCreatedAt(recentTripWithHigherId, recentCreation);
        setCreatedAt(olderTrip, recentCreation.minusDays(1));

        var mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        mockMvc.perform(get("/api/trips/plans").param("page", "0").param("size", "2").cookie(accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(2))
                .andExpect(jsonPath("$.content[0].id").value(recentTripWithHigherId.getId().intValue()))
                .andExpect(jsonPath("$.content[1].id").value(recentTrip.getId().intValue()))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));

        mockMvc.perform(get("/api/trips/plans").param("page", "1").param("size", "2").cookie(accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].id").value(olderTrip.getId().intValue()))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.size").value(2))
                .andExpect(jsonPath("$.totalElements").value(3))
                .andExpect(jsonPath("$.totalPages").value(2));
    }

    @Test
    @Transactional
    void limitsRequestedTripPlanPageSizeToOneHundred() throws Exception {
        Long memberId = 7L;
        Cookie accessToken = authenticateMember(memberId);
        for (int index = 0; index < 101; index++) {
            tripRepository.save(Trip.create(memberId, "여행 " + index, null, null));
        }

        MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build()
                .perform(get("/api/trips/plans").param("size", "200").cookie(accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(100))
                .andExpect(jsonPath("$.page").value(0))
                .andExpect(jsonPath("$.size").value(100))
                .andExpect(jsonPath("$.totalElements").value(101))
                .andExpect(jsonPath("$.totalPages").value(2));
    }

    @Test
    void rejectsTripPlanReadsWithoutAccessToken() throws Exception {
        var mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        mockMvc.perform(get("/api/trips/plans/{planId}", 42L))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/trips/plans"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @Transactional
    void updatesTitleAndKeepsOmittedDates() throws Exception {
        Cookie accessToken = authenticateMember(7L);
        Trip trip = tripRepository.save(Trip.create(7L, "부산 여행", START_DATE, END_DATE));

        patchPlan(trip.getId(), accessToken, """
                {"title": "  겨울 부산 여행  "}
                """)
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        assertThat(reloadTrip(trip))
                .extracting(Trip::getTitle, Trip::getStartDate, Trip::getEndDate)
                .containsExactly("겨울 부산 여행", START_DATE, END_DATE);
    }

    @Test
    @Transactional
    void updatesProvidedStartDateAndKeepsOmittedEndDate() throws Exception {
        Cookie accessToken = authenticateMember(7L);
        Trip trip = tripRepository.save(Trip.create(7L, "부산 여행", START_DATE, END_DATE));

        patchPlan(trip.getId(), accessToken, """
                {"title": "부산 여행", "startDate": "2026-12-20"}
                """)
                .andExpect(status().isNoContent());

        assertThat(reloadTrip(trip))
                .extracting(Trip::getStartDate, Trip::getEndDate)
                .containsExactly(LocalDate.of(2026, 12, 20), END_DATE);
    }

    @Test
    @Transactional
    void clearsDatesWhenBothAreExplicitlyNull() throws Exception {
        Cookie accessToken = authenticateMember(7L);
        Trip trip = tripRepository.save(Trip.create(7L, "부산 여행", START_DATE, END_DATE));

        patchPlan(trip.getId(), accessToken, """
                {"title": "부산 여행", "startDate": null, "endDate": null}
                """)
                .andExpect(status().isNoContent());

        Trip reloadedTrip = reloadTrip(trip);
        assertThat(reloadedTrip.getStartDate()).isNull();
        assertThat(reloadedTrip.getEndDate()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"{}", "{\"title\": null}", "{\"title\": \"  \"}"})
    @Transactional
    void rejectsMissingNullOrBlankTitle(String body) throws Exception {
        Cookie accessToken = authenticateMember(7L);
        Trip trip = tripRepository.save(Trip.create(7L, "부산 여행", START_DATE, END_DATE));

        patchPlan(trip.getId(), accessToken, body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DT001"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{\"title\": \"제주 여행\", \"endDate\": null}",
            "{\"title\": \"제주 여행\", \"startDate\": \"2026-12-22\"}"
    })
    @Transactional
    void rejectsInvalidDateChangesWithoutApplyingAnyFields(String body) throws Exception {
        Cookie accessToken = authenticateMember(7L);
        Trip trip = tripRepository.save(Trip.create(7L, "부산 여행", START_DATE, END_DATE));

        patchPlan(trip.getId(), accessToken, body)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("DT002"));

        assertThat(reloadTrip(trip))
                .extracting(Trip::getTitle, Trip::getStartDate, Trip::getEndDate)
                .containsExactly("부산 여행", START_DATE, END_DATE);
    }

    @Test
    @Transactional
    void rejectsUpdatesToMissingAndOtherMembersTrips() throws Exception {
        Cookie accessToken = authenticateMember(7L);
        Trip otherMembersTrip = tripRepository.save(Trip.create(9L, "부산 여행", START_DATE, END_DATE));
        String body = """
                {"title": "제주 여행"}
                """;

        patchPlan(otherMembersTrip.getId(), accessToken, body)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TRIP001"));
        patchPlan(Long.MAX_VALUE, accessToken, body)
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TRIP001"));

        assertThat(reloadTrip(otherMembersTrip).getTitle()).isEqualTo("부산 여행");
    }

    @Test
    void rejectsTripUpdateWithoutAccessToken() throws Exception {
        MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build()
                .perform(patch("/api/trips/plans/{planId}", 42L)
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": "제주 여행"}
                                """))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @Transactional
    void deletesTripOwnedByAuthenticatedMember() throws Exception {
        Long memberId = 7L;
        Cookie accessToken = authenticateMember(memberId);
        Trip trip = tripRepository.save(Trip.create(memberId, "부산 여행", START_DATE, END_DATE));

        MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build()
                .perform(delete("/api/trips/plans/{planId}", trip.getId())
                        .with(csrf()).cookie(accessToken))
                .andExpect(status().isNoContent())
                .andExpect(content().string(""));

        entityManager.flush();
        assertThat(jdbcTemplate.queryForObject("SELECT COUNT(*) FROM trip WHERE id = ?", Long.class, trip.getId()))
                .isZero();
    }

    @Test
    @Transactional
    void rejectsDeletingAnotherMembersTrip() throws Exception {
        Cookie accessToken = authenticateMember(7L);
        Trip otherMembersTrip = tripRepository.save(Trip.create(9L, "부산 여행", START_DATE, END_DATE));

        MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build()
                .perform(delete("/api/trips/plans/{planId}", otherMembersTrip.getId())
                        .with(csrf()).cookie(accessToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TRIP001"));

        assertThat(reloadTrip(otherMembersTrip).getTitle()).isEqualTo("부산 여행");
    }

    @Test
    void rejectsDeletingMissingTrip() throws Exception {
        Cookie accessToken = authenticateMember(7L);

        MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build()
                .perform(delete("/api/trips/plans/{planId}", Long.MAX_VALUE)
                        .with(csrf()).cookie(accessToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("TRIP001"));
    }

    @Test
    @Transactional
    void rejectsDeletingTripWithoutAccessToken() throws Exception {
        Trip trip = tripRepository.save(Trip.create(7L, "부산 여행", START_DATE, END_DATE));

        MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build()
                .perform(delete("/api/trips/plans/{planId}", trip.getId()).with(csrf()))
                .andExpect(status().isUnauthorized());

        assertThat(reloadTrip(trip).getTitle()).isEqualTo("부산 여행");
    }

    private ResultActions patchPlan(Long planId, Cookie accessToken, String body) throws Exception {
        return MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build()
                .perform(patch("/api/trips/plans/{planId}", planId)
                        .with(csrf())
                        .cookie(accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body));
    }

    private Trip reloadTrip(Trip trip) {
        entityManager.flush();
        entityManager.clear();
        return tripRepository.findByIdAndMemberId(trip.getId(), trip.getMemberId()).orElseThrow();
    }

    private void setCreatedAt(Trip trip, LocalDateTime createdAt) {
        jdbcTemplate.update("UPDATE trip SET created_at = ? WHERE id = ?", createdAt, trip.getId());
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
