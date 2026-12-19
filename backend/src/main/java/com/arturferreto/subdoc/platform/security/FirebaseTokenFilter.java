package com.arturferreto.subdoc.platform.security;

import com.arturferreto.subdoc.identity.application.ResolveCurrentUser;
import com.arturferreto.subdoc.identity.application.port.IdTokenVerifier;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.VerifiedIdentity;
import com.arturferreto.subdoc.platform.logging.CloudLoggingFormatter;
import com.arturferreto.subdoc.shared.domain.DomainException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.List;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

final class FirebaseTokenFilter extends OncePerRequestFilter {

  static final String SESSION_AUTHORITY = "SESSION";
  static final String ACTIVE_USER_AUTHORITY = "ACTIVE_USER";
  private static final String BEARER = "Bearer ";

  private final IdTokenVerifier verifier;
  private final ResolveCurrentUser resolver;
  private final RequestMatcher sessionRequest;
  private final RequestMatcher publicRequest;
  private final HandlerExceptionResolver exceptionResolver;

  FirebaseTokenFilter(
      IdTokenVerifier verifier,
      ResolveCurrentUser resolver,
      RequestMatcher sessionRequest,
      RequestMatcher publicRequest,
      HandlerExceptionResolver exceptionResolver) {
    this.verifier = verifier;
    this.resolver = resolver;
    this.sessionRequest = sessionRequest;
    this.publicRequest = publicRequest;
    this.exceptionResolver = exceptionResolver;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    return publicRequest.matches(request);
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    String token = bearerToken(request);
    if (token == null) {
      chain.doFilter(request, response);
      return;
    }
    Authentication authentication;
    try {
      authentication = authenticate(token, request);
    } catch (DomainException e) {
      SecurityContextHolder.clearContext();
      exceptionResolver.resolveException(request, response, null, e);
      return;
    }
    SecurityContext context = SecurityContextHolder.createEmptyContext();
    context.setAuthentication(authentication);
    SecurityContextHolder.setContext(context);
    try {
      chain.doFilter(request, response);
    } finally {
      MDC.remove(CloudLoggingFormatter.USER_ID_MDC_KEY);
    }
  }

  private Authentication authenticate(String token, HttpServletRequest request) {
    VerifiedIdentity identity = verifier.verify(token);
    if (sessionRequest.matches(request)) {
      return new PreAuthenticatedAuthenticationToken(
          identity, null, List.of(new SimpleGrantedAuthority(SESSION_AUTHORITY)));
    }
    CurrentUser currentUser = resolver.resolve(identity);
    MDC.put(CloudLoggingFormatter.USER_ID_MDC_KEY, currentUser.id().value());
    return new PreAuthenticatedAuthenticationToken(
        currentUser,
        null,
        List.of(
            new SimpleGrantedAuthority(ACTIVE_USER_AUTHORITY),
            new SimpleGrantedAuthority("ROLE_" + currentUser.role().name())));
  }

  private static String bearerToken(HttpServletRequest request) {
    String header = request.getHeader(HttpHeaders.AUTHORIZATION);
    if (header == null || !header.regionMatches(true, 0, BEARER, 0, BEARER.length())) {
      return null;
    }
    String token = header.substring(BEARER.length()).strip();
    return token.isEmpty() ? null : token;
  }
}
