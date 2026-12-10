package com.njoytrip.adapter.security.token;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.BDDMockito.then;
import static org.mockito.Mockito.mock;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import com.njoytrip.adapter.security.SecurityErrorHandler;
import com.njoytrip.adapter.security.PublicApiRequestMatcher;
import com.njoytrip.application.auth.TokenClaims;
import com.njoytrip.application.auth.TokenErrorCode;
import com.njoytrip.application.auth.provider.TokenFinder;
import com.njoytrip.application.common.BusinessException;
import com.njoytrip.application.member.provider.MemberFinder;
import com.njoytrip.domain.member.Member;
import com.njoytrip.domain.member.enums.MemberRole;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.Cookie;
import tools.jackson.databind.ObjectMapper;

class JwtAuthenticationFilterTest {

	private final TokenFinder tokenFinder = mock(TokenFinder.class);
	private final MemberFinder memberFinder = mock(MemberFinder.class);
	private final JwtAuthenticationFilter filter = new JwtAuthenticationFilter(
		tokenFinder, memberFinder, new SecurityErrorHandler(new ObjectMapper()),
		new PublicApiRequestMatcher());

	@AfterEach
	void clearContext() {
		SecurityContextHolder.clearContext();
	}

	@Test
	void rejectNoAuth() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.setRequestURI("/api/member");
		MockHttpServletResponse response = new MockHttpServletResponse();
		FilterChain chain = mock(FilterChain.class);

		filter.doFilter(request, response, chain);

		assertThat(response.getStatus()).isEqualTo(401);
		then(chain).shouldHaveNoInteractions();
		then(tokenFinder).shouldHaveNoInteractions();
	}

	@Test
	void rejectOtherCookie() throws Exception {
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.setRequestURI("/api/member");
		request.setCookies(new Cookie("refreshToken", "refresh"));
		MockHttpServletResponse response = new MockHttpServletResponse();
		FilterChain chain = mock(FilterChain.class);

		filter.doFilter(request, response, chain);

		assertThat(response.getStatus()).isEqualTo(401);
		then(chain).shouldHaveNoInteractions();
		then(tokenFinder).shouldHaveNoInteractions();
	}

	@Test
	void rejectBlankAccessCookie() throws Exception {
		MockHttpServletRequest request = request("/api/member", " ");
		MockHttpServletResponse response = new MockHttpServletResponse();
		FilterChain chain = mock(FilterChain.class);

		filter.doFilter(request, response, chain);

		assertThat(response.getStatus()).isEqualTo(401);
		then(chain).shouldHaveNoInteractions();
		then(tokenFinder).shouldHaveNoInteractions();
	}

	@Test
	void skipExcludedPaths() throws Exception {
		for (String path : List.of("/oauth2/authorization/google", "/api/auth/csrf", "/api/attractions")) {
			MockHttpServletRequest request = request(path, "access");
			request.setMethod("GET");
			MockHttpServletResponse response = new MockHttpServletResponse();
			FilterChain chain = mock(FilterChain.class);

			filter.doFilter(request, response, chain);

			then(chain).should().doFilter(request, response);
		}
		for (String path : List.of("/api/auth/logout", "/api/members/onboarding", "/api/auth/reissue")) {
			MockHttpServletRequest request = request(path, "access");
			request.setMethod("POST");
			MockHttpServletResponse response = new MockHttpServletResponse();
			FilterChain chain = mock(FilterChain.class);

			filter.doFilter(request, response, chain);
			then(chain).should().doFilter(request, response);
		}
		then(tokenFinder).shouldHaveNoInteractions();
	}

	@Test
	void invalidToken() throws Exception {
		MockHttpServletRequest request = request("/api/member", "invalid");
		MockHttpServletResponse response = new MockHttpServletResponse();
		FilterChain chain = mock(FilterChain.class);
		given(tokenFinder.verifyAccessToken("invalid"))
			.willThrow(new BusinessException(TokenErrorCode.TOKEN_UNAUTHORIZED));

		filter.doFilter(request, response, chain);

		assertThat(response.getStatus()).isEqualTo(401);
		assertThat(response.getContentAsString()).contains("S001", "인증이 실패하였습니다.");
		then(chain).shouldHaveNoInteractions();
	}

	@Test
	void validToken() throws Exception {
		MockHttpServletRequest request = request("/api/member", "valid");
		MockHttpServletResponse response = new MockHttpServletResponse();
		FilterChain chain = mock(FilterChain.class);
		given(tokenFinder.verifyAccessToken("valid"))
			.willReturn(new TokenClaims(UUID.randomUUID(), 1L, UUID.randomUUID(), Instant.now().plusSeconds(60)));
		Member member = mock(Member.class);
		given(memberFinder.findById(1L)).willReturn(member);
		given(member.isActive()).willReturn(true);
		given(member.getRole()).willReturn(MemberRole.USER);

		filter.doFilter(request, response, chain);

		assertThat(SecurityContextHolder.getContext().getAuthentication().getPrincipal()).isEqualTo(1L);
		assertThat(SecurityContextHolder.getContext().getAuthentication().getAuthorities())
			.extracting("authority").containsExactly("ROLE_USER");
		then(chain).should().doFilter(request, response);
	}

	@Test
	void rejectInactiveMember() throws Exception {
		MockHttpServletRequest request = request("/api/member", "valid");
		MockHttpServletResponse response = new MockHttpServletResponse();
		FilterChain chain = mock(FilterChain.class);
		given(tokenFinder.verifyAccessToken("valid"))
			.willReturn(new TokenClaims(UUID.randomUUID(), 1L, UUID.randomUUID(), Instant.now().plusSeconds(60)));
		Member member = mock(Member.class);
		given(memberFinder.findById(1L)).willReturn(member);

		filter.doFilter(request, response, chain);

		assertThat(response.getStatus()).isEqualTo(401);
		then(chain).shouldHaveNoInteractions();
	}

	@Test
	void skipReissueWithExpiredAccess() throws Exception {
		MockHttpServletRequest request = request("/api/auth/reissue", "expired");
		request.setMethod("POST");
		MockHttpServletResponse response = new MockHttpServletResponse();
		FilterChain chain = mock(FilterChain.class);

		filter.doFilter(request, response, chain);

		then(chain).should().doFilter(request, response);
		then(tokenFinder).shouldHaveNoInteractions();
	}

	@Test
	void attractionReadsArePublicButWritesRequireAuthentication() throws Exception {
		MockHttpServletRequest read = request("/api/attractions/1", "invalid");
		read.setMethod("GET");
		MockHttpServletResponse readResponse = new MockHttpServletResponse();
		FilterChain chain = mock(FilterChain.class);

		filter.doFilter(read, readResponse, chain);
		then(chain).should().doFilter(read, readResponse);

		MockHttpServletRequest write = new MockHttpServletRequest();
		write.setRequestURI("/api/attractions/1");
		write.setMethod("POST");
		MockHttpServletResponse writeResponse = new MockHttpServletResponse();

		filter.doFilter(write, writeResponse, chain);

		assertThat(writeResponse.getStatus()).isEqualTo(401);
		then(tokenFinder).shouldHaveNoInteractions();
	}

	private MockHttpServletRequest request(String path, String accessToken) {
		MockHttpServletRequest request = new MockHttpServletRequest();
		request.setRequestURI(path);
		request.setCookies(new Cookie("accessToken", accessToken));
		return request;
	}
}
