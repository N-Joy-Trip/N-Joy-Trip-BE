package com.njoytrip.adapter.security;

import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.never;
import static org.mockito.BDDMockito.given;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import java.util.List;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.context.WebApplicationContext;

import com.njoytrip.application.auth.provider.TokenLifeCycle;
import com.njoytrip.application.member.MemberModifyService;
import com.njoytrip.adapter.security.oauth.GoogleLoginSuccessHandler;
import com.njoytrip.application.auth.TokenPair;

import jakarta.servlet.http.Cookie;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest
class SecurityFlowTest {

	@Autowired
	private WebApplicationContext context;

	@MockitoBean
	private TokenLifeCycle tokenLifeCycle;

	@MockitoBean
	private MemberModifyService memberLifeCycle;

	@Value("${auth.frontend-origin}")
	private String frontendOrigin;

	@Test
	void logoutRoute() throws Exception {
		MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build()
			.perform(post("/api/auth/logout")
				.with(csrf())
				.cookie(new Cookie("refreshToken", "refresh")))
			.andExpect(status().isNoContent())
			.andExpect(header().string(HttpHeaders.SET_COOKIE,
				org.hamcrest.Matchers.containsString("Max-Age=0")));

		then(tokenLifeCycle).should().logout(null, "refresh");
	}

	@Test
	void csrfRequired() throws Exception {
		MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build()
			.perform(post("/api/auth/logout")
				.cookie(new Cookie("refreshToken", "refresh")))
			.andExpect(status().isForbidden());

		then(tokenLifeCycle).should(never()).logout(null, "refresh");
	}

	@Test
	void csrfEndpoint() throws Exception {
		MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build()
			.perform(get("/api/auth/csrf"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.token").isNotEmpty());
	}

	@Test
	void csrfResponseTokenCanAuthorizeRequest() throws Exception {
		MockMvc mvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
		var csrfResponse = mvc.perform(get("/api/auth/csrf"))
			.andExpect(status().isOk())
			.andReturn().getResponse();
		String token = JsonMapper.builder().build()
			.readTree(csrfResponse.getContentAsString()).get("token").asText();

		mvc.perform(post("/api/members/onboarding")
				.cookie(csrfResponse.getCookies())
				.header("X-XSRF-TOKEN", token)
				.contentType("application/json")
				.content("{\"nickname\":\"여행자\"}"))
			.andExpect(status().isUnauthorized());
	}

	@Test
	void oauthFailure() throws Exception {
		MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build()
			.perform(get("/login/oauth2/code/google").param("error", "access_denied"))
			.andExpect(status().is3xxRedirection())
			.andExpect(redirectedUrl(frontendOrigin + "/login?error=oauth"));
	}

	@Test
	void sessionOnlyCannotAccessMemberApi() throws Exception {
		MockHttpSession session = new MockHttpSession();
		session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY,
			new SecurityContextImpl(new UsernamePasswordAuthenticationToken(1L, null,
				List.of(new SimpleGrantedAuthority("ROLE_USER")))));

		MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build()
			.perform(get("/api/members/me").session(session))
			.andExpect(status().isUnauthorized());
	}

	@Test
	void onboardingApi() throws Exception {
		given(tokenLifeCycle.completeOnboarding("google-subject", "여행자"))
			.willReturn(new TokenPair("access", "refresh"));
		MockHttpSession session = new MockHttpSession();
		session.setAttribute(GoogleLoginSuccessHandler.ONBOARDING_SUBJECT, "google-subject");

		MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build()
			.perform(post("/api/members/onboarding")
				.with(csrf())
				.session(session)
				.contentType("application/json")
				.content("{\"nickname\":\"여행자\"}"))
			.andExpect(status().isNoContent())
			.andExpect(header().stringValues(HttpHeaders.SET_COOKIE,
				org.hamcrest.Matchers.hasItem(org.hamcrest.Matchers.containsString("accessToken=access"))));
		org.assertj.core.api.Assertions.assertThat(session.isInvalid()).isTrue();
	}

	@Test
	void onboardingRequiresGoogleSession() throws Exception {
		MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build()
			.perform(post("/api/members/onboarding")
				.with(csrf())
				.contentType("application/json")
				.content("{\"nickname\":\"여행자\"}"))
			.andExpect(status().isUnauthorized());
	}
}
