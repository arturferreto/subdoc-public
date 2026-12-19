package com.arturferreto.subdoc.platform.web;

import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.util.ContentCachingRequestWrapper;

@Component
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
class BodySizeLimit extends OncePerRequestFilter {

  static final int MAX_BYTES = 1024 * 1024;

  private final HandlerExceptionResolver exceptionResolver;

  BodySizeLimit(@Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver) {
    this.exceptionResolver = exceptionResolver;
  }

  @Override
  protected boolean shouldNotFilter(HttpServletRequest request) {
    String path = request.getRequestURI();
    return !path.startsWith("/v1/") || path.equals("/v1/imports");
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    long length = request.getContentLengthLong();
    if (length > MAX_BYTES) {
      exceptionResolver.resolveException(request, response, null, tooLarge());
      return;
    }
    chain.doFilter(length < 0 ? counted(request) : request, response);
  }

  private static HttpServletRequest counted(HttpServletRequest request) {
    return new ContentCachingRequestWrapper(request, MAX_BYTES) {
      @Override
      protected void handleContentOverflow(int contentCacheLimit) {
        throw tooLarge();
      }
    };
  }

  private static DomainException tooLarge() {
    return DomainException.invalid(
        "body", FieldErrorCode.MAX_LENGTH, "The body must have at most 1 MB");
  }
}
