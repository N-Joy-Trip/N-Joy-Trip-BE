package com.njoytrip.config;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.Customizer;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.util.matcher.IpAddressMatcher;
import org.springframework.util.StringUtils;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.njoytrip.adapter.security.SecurityErrorHandler;
import com.njoytrip.adapter.security.PublicApiRequestMatcher;
import com.njoytrip.adapter.security.oauth.GoogleLoginSuccessHandler;
import com.njoytrip.adapter.security.token.JwtAuthenticationFilter;
import com.njoytrip.adapter.security.token.TokenLogoutHandler;

@Configuration
@EnableWebSecurity
public class SecurityConfig {

	@Value("${auth.frontend-origin}")
	private String frontendOrigin;

	@Value("${auth.frontend-origin-www:}")
	private String frontendOriginWww;

	@Bean
	public SecurityFilterChain filterChain(HttpSecurity http,
		GoogleLoginSuccessHandler googleLoginSuccessHandler,
		JwtAuthenticationFilter jwtAuthenticationFilter,
		@Value("${monitoring.prometheus-source:127.0.0.1/32}") String prometheusSource,
		TokenLogoutHandler tokenLogoutHandler,
		PublicApiRequestMatcher publicApiRequestMatcher,
		SecurityErrorHandler securityErrorHandler) throws Exception {

		IpAddressMatcher prometheusClient = new IpAddressMatcher(prometheusSource);

		http
			.authorizeHttpRequests(authorize -> authorize
				.requestMatchers("/actuator/health").permitAll()
				.requestMatchers("/actuator/prometheus").access((authentication, context) ->
					new AuthorizationDecision(
						prometheusClient.matches(context.getRequest())))
				.requestMatchers("/oauth2/**", "/login/oauth2/**").permitAll()
				.requestMatchers(HttpMethod.POST, "/api/attractions").hasRole("ADMIN")
				.requestMatchers(HttpMethod.PATCH, "/api/attractions/**").hasRole("ADMIN")
				.requestMatchers(HttpMethod.DELETE, "/api/attractions/**").hasRole("ADMIN")
				.requestMatchers(publicApiRequestMatcher).permitAll()
				.anyRequest().authenticated()
			)
			.csrf(csrf -> {
				csrf.spa();
				csrf.csrfTokenRequestHandler(new XorCsrfTokenRequestAttributeHandler());
			})
			.cors(Customizer.withDefaults())
			.oauth2Login(oauth2 -> oauth2
				.successHandler(googleLoginSuccessHandler)
				.failureHandler((request, response, exception) ->
					response.sendRedirect(frontendOrigin + "/login?error=oauth"))
			)
			.logout(logout -> logout
				.logoutUrl("/api/auth/logout")
				.logoutSuccessHandler(tokenLogoutHandler)
			)
			.exceptionHandling(exceptions -> exceptions
				.authenticationEntryPoint(securityErrorHandler)
				.accessDeniedHandler(securityErrorHandler)
			)
			.addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);

		return http.build();
	}

	@Bean
	public FilterRegistrationBean<JwtAuthenticationFilter> jwtFilterRegistration(
		JwtAuthenticationFilter jwtAuthenticationFilter) {
		FilterRegistrationBean<JwtAuthenticationFilter> registration = new FilterRegistrationBean<>();
		registration.setFilter(jwtAuthenticationFilter);
		registration.setEnabled(false);
		return registration;
	}

	@Bean
	CorsConfigurationSource corsConfigurationSource() {
		CorsConfiguration cors = new CorsConfiguration();
		cors.addAllowedOrigin(frontendOrigin);
		if (StringUtils.hasText(frontendOriginWww)) {
			cors.addAllowedOrigin(frontendOriginWww);
		}
		cors.setAllowedMethods(List.of("GET", "POST", "PATCH", "DELETE", "OPTIONS"));
		cors.setAllowedHeaders(List.of("Content-Type", "X-XSRF-TOKEN"));
		cors.setAllowCredentials(true);

		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/**", cors);
		return source;
	}
}
