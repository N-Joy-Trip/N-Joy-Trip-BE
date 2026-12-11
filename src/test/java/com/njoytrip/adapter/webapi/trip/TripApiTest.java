package com.njoytrip.adapter.webapi.trip;

import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

import com.njoytrip.application.member.MemberQueryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import com.njoytrip.application.auth.TokenClaims;
import com.njoytrip.application.auth.provider.TokenFinder;
import com.njoytrip.application.member.provider.MemberFinder;
import com.njoytrip.application.trip.provider.TripCreator;
import com.njoytrip.domain.member.Member;
import com.njoytrip.domain.member.enums.MemberRole;
import com.njoytrip.domain.trip.Trip;

import jakarta.servlet.http.Cookie;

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

    @Test
    void createsTripForAuthenticatedMember() throws Exception {
        Long memberId = 7L;
        LocalDate startDate = LocalDate.of(2026, 12, 19);
        LocalDate endDate = LocalDate.of(2026, 12, 21);

        given(tokenFinder.verifyAccessToken("valid"))
                .willReturn(new TokenClaims(
                        UUID.randomUUID(), memberId, UUID.randomUUID(), Instant.now().plusSeconds(60)
                ));

        Member member = mock(Member.class);
        given(memberFinder.findById(memberId)).willReturn(member);
        given(member.isActive()).willReturn(true);
        given(member.getRole()).willReturn(MemberRole.USER);

        Trip savedTrip = mock(Trip.class);
        given(savedTrip.getId()).willReturn(42L);
        given(tripCreator.create(memberId, "부산 여행", startDate, endDate))
                .willReturn(savedTrip);

        MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build()
                .perform(post("/api/trips/plans")
                        .with(csrf())
                        .cookie(new Cookie("accessToken", "valid"))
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
}
