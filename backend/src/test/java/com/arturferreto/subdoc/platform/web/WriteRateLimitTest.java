package com.arturferreto.subdoc.platform.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

class WriteRateLimitTest {

  private final AtomicLong millis =
      new AtomicLong(Instant.parse("2026-10-16T12:00:30Z").toEpochMilli());

  private final Clock clock =
      new Clock() {
        @Override
        public ZoneId getZone() {
          return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
          return this;
        }

        @Override
        public Instant instant() {
          return Instant.ofEpochMilli(millis.get());
        }
      };

  private final WriteRateLimit limit = new WriteRateLimit(clock);

  @AfterEach
  void signOut() {
    SecurityContextHolder.clearContext();
  }

  @Test
  void theWriteBeyondSixtyInAMinuteIsRefusedUntilTheNextMinute() {
    signIn("ana");
    for (int i = 0; i < WriteRateLimit.PER_MINUTE; i++) {
      assertThat(passes("POST")).isTrue();
    }
    MockHttpServletResponse response = new MockHttpServletResponse();

    assertThatThrownBy(() -> limit.preHandle(request("PATCH"), response, null))
        .isInstanceOfSatisfying(
            DomainException.class, e -> assertThat(e.code()).isEqualTo(ProblemCode.RATE_LIMITED));
    assertThat(response.getHeader("Retry-After")).isEqualTo("30");
    assertThat(passes("GET")).isTrue();
    signIn("bia");
    assertThat(passes("DELETE")).isTrue();

    signIn("ana");
    millis.addAndGet(30_000);
    assertThat(passes("PUT")).isTrue();
  }

  @Test
  void aRequestWithoutAnAppUserIsNotCounted() {
    for (int i = 0; i <= WriteRateLimit.PER_MINUTE; i++) {
      assertThat(passes("POST")).isTrue();
    }
  }

  private void signIn(String id) {
    SecurityContextHolder.getContext()
        .setAuthentication(
            new TestingAuthenticationToken(
                new CurrentUser(new UserId(id), Role.TEACHER, id + "@school.example"), null));
  }

  private boolean passes(String method) {
    return limit.preHandle(request(method), new MockHttpServletResponse(), null);
  }

  private static MockHttpServletRequest request(String method) {
    return new MockHttpServletRequest(method, "/v1/substitutions");
  }
}
