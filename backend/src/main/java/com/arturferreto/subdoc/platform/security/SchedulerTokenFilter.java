package com.arturferreto.subdoc.platform.security;

import com.arturferreto.subdoc.shared.domain.DomainException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

final class SchedulerTokenFilter extends OncePerRequestFilter {

  static final String SCHEDULER_AUTHORITY = "SCHEDULER";

  private static final String BEARER = "Bearer ";

  private final SchedulerTokenVerifier verifier;
  private final HandlerExceptionResolver exceptionResolver;

  SchedulerTokenFilter(
      SchedulerTokenVerifier verifier, HandlerExceptionResolver exceptionResolver) {
    this.verifier = verifier;
    this.exceptionResolver = exceptionResolver;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String header = request.getHeader(HttpHeaders.AUTHORIZATION);
    if (header == null || !header.regionMatches(true, 0, BEARER, 0, BEARER.length())) {
      chain.doFilter(request, response);
      return;
    }
    try {
      verifier.verify(header.substring(BEARER.length()).strip());
    } catch (DomainException e) {
      SecurityContextHolder.clearContext();
      exceptionResolver.resolveException(request, response, null, e);
      return;
    }
    SecurityContext context = SecurityContextHolder.createEmptyContext();
    context.setAuthentication(
        new PreAuthenticatedAuthenticationToken(
            "scheduler", null, List.of(new SimpleGrantedAuthority(SCHEDULER_AUTHORITY))));
    SecurityContextHolder.setContext(context);
    chain.doFilter(request, response);
  }
}
