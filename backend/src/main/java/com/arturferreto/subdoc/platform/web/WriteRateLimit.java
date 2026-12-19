package com.arturferreto.subdoc.platform.web;

import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Clock;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpHeaders;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Component
class WriteRateLimit implements HandlerInterceptor, WebMvcConfigurer {

  static final int PER_MINUTE = 60;
  private static final Set<String> READS = Set.of("GET", "HEAD", "OPTIONS");

  private final Clock clock;

  private final Map<UserId, Window> windows = new ConcurrentHashMap<>();

  private record Window(long minute, int writes) {}

  WriteRateLimit(Clock clock) {
    this.clock = clock;
  }

  @Override
  public void addInterceptors(InterceptorRegistry registry) {
    registry.addInterceptor(this).addPathPatterns("/v1/**");
  }

  @Override
  public boolean preHandle(
      HttpServletRequest request, HttpServletResponse response, Object handler) {
    Authentication auth = SecurityContextHolder.getContext().getAuthentication();
    if (READS.contains(request.getMethod())
        || auth == null
        || !(auth.getPrincipal() instanceof CurrentUser user)) {
      return true;
    }
    long now = clock.millis();
    long minute = now / 60_000;
    Window window =
        windows.merge(
            user.id(),
            new Window(minute, 1),
            (old, first) -> old.minute() == minute ? new Window(minute, old.writes() + 1) : first);
    if (window.writes() > PER_MINUTE) {
      response.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(60 - now / 1000 % 60));
      throw new DomainException(
          ProblemCode.RATE_LIMITED, "At most " + PER_MINUTE + " writes a minute");
    }
    return true;
  }
}
