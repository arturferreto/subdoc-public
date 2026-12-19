package com.arturferreto.subdoc.platform.security;

import com.arturferreto.subdoc.identity.application.ResolveCurrentUser;
import com.arturferreto.subdoc.identity.application.port.IdTokenVerifier;
import com.google.auth.oauth2.TokenVerifier;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.servlet.HandlerExceptionResolver;

@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@EnableMethodSecurity
public class SecurityConfig {

  @Bean
  SchedulerTokenVerifier schedulerTokenVerifier(
      @Value("${app.jobs.audience}") String audience,
      @Value("${app.jobs.invoker-email}") String invokerEmail) {
    return new SchedulerTokenVerifier(
        TokenVerifier.newBuilder()
            .setIssuer(SchedulerTokenVerifier.GOOGLE_ISSUER)
            .setAudience(audience)
            .build(),
        audience,
        invokerEmail);
  }

  @Bean
  @Order(1)
  SecurityFilterChain jobSecurity(
      HttpSecurity http,
      SchedulerTokenVerifier verifier,
      @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver)
      throws Exception {
    return stateless(http.securityMatcher("/internal/**"), exceptionResolver)
        .addFilterBefore(
            new SchedulerTokenFilter(verifier, exceptionResolver),
            AnonymousAuthenticationFilter.class)
        .authorizeHttpRequests(
            requests ->
                requests.anyRequest().hasAuthority(SchedulerTokenFilter.SCHEDULER_AUTHORITY))
        .build();
  }

  @Bean
  @Order(2)
  SecurityFilterChain apiSecurity(
      HttpSecurity http,
      IdTokenVerifier verifier,
      ResolveCurrentUser resolver,
      @Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver)
      throws Exception {
    PathPatternRequestMatcher.Builder paths = PathPatternRequestMatcher.withDefaults();
    RequestMatcher sessionRequest = paths.matcher(HttpMethod.POST, "/v1/session");
    RequestMatcher publicRequest =
        new OrRequestMatcher(
            paths.matcher(HttpMethod.GET, "/v1/health"),
            paths.matcher(HttpMethod.GET, "/actuator/health/**"),
            paths.matcher("/error"));
    FirebaseTokenFilter tokenFilter =
        new FirebaseTokenFilter(
            verifier, resolver, sessionRequest, publicRequest, exceptionResolver);

    return stateless(http, exceptionResolver)
        .addFilterBefore(tokenFilter, AnonymousAuthenticationFilter.class)
        .authorizeHttpRequests(
            requests ->
                requests
                    .requestMatchers(publicRequest)
                    .permitAll()
                    .requestMatchers(sessionRequest)
                    .hasAuthority(FirebaseTokenFilter.SESSION_AUTHORITY)
                    .requestMatchers(paths.matcher("/v1/**"))
                    .hasAuthority(FirebaseTokenFilter.ACTIVE_USER_AUTHORITY)
                    .anyRequest()
                    .denyAll())
        .build();
  }

  private static HttpSecurity stateless(
      HttpSecurity http, HandlerExceptionResolver exceptionResolver) throws Exception {
    return http.csrf(csrf -> csrf.disable())
        .httpBasic(basic -> basic.disable())
        .formLogin(form -> form.disable())
        .logout(logout -> logout.disable())
        .requestCache(cache -> cache.disable())
        .sessionManagement(
            session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
        .exceptionHandling(
            handling ->
                handling
                    .authenticationEntryPoint(
                        (request, response, ex) ->
                            exceptionResolver.resolveException(request, response, null, ex))
                    .accessDeniedHandler(
                        (request, response, ex) ->
                            exceptionResolver.resolveException(request, response, null, ex)));
  }
}
