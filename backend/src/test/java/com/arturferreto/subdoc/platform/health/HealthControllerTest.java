package com.arturferreto.subdoc.platform.health;

import static org.assertj.core.api.Assertions.assertThat;

import com.arturferreto.subdoc.identity.application.InMemoryIdentityStore;
import com.arturferreto.subdoc.identity.application.ResolveCurrentUser;
import com.arturferreto.subdoc.identity.application.port.IdTokenVerifier;
import com.arturferreto.subdoc.identity.domain.EmailDomainPolicy;
import com.arturferreto.subdoc.platform.security.SecurityConfig;
import com.arturferreto.subdoc.platform.web.problem.Problems;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@WebMvcTest(
    properties = "app.health.cache-ttl=0s",
    controllers = HealthController.class,
    excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class)
@Import({SecurityConfig.class, Problems.class, HealthControllerTest.Fakes.class})
class HealthControllerTest {

  private static final String TRACEPARENT =
      "00-4bf92f3577b34da6a3ce929d0e0e4736-00f067aa0ba902b7-01";

  @Autowired private MockMvcTester mvc;
  @Autowired private AtomicBoolean databaseUp;

  @BeforeEach
  void resetDatabase() {
    databaseUp.set(true);
  }

  @Test
  void reportsUpWhenFirestoreAnswers() {
    MvcTestResult result = mvc.get().uri("/v1/health").exchange();

    assertThat(result).hasStatusOk().hasContentType(MediaType.APPLICATION_JSON);
    assertThat(result).headers().hasValue("Cache-Control", "no-store");
    assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("UP");
    assertThat(result).bodyJson().extractingPath("$.firestore").isEqualTo("UP");
    assertThat(result).bodyJson().extractingPath("$.time").isEqualTo("2026-10-13T15:00:00Z");
    assertThat(result).bodyJson().extractingPath("$.version").isNotNull();
  }

  @Test
  void reportsDownWith503WhenFirestoreFails() {
    databaseUp.set(false);

    MvcTestResult result = mvc.get().uri("/v1/health").exchange();

    assertThat(result).hasStatus(HttpStatus.SERVICE_UNAVAILABLE);
    assertThat(result).bodyJson().extractingPath("$.status").isEqualTo("DOWN");
    assertThat(result).bodyJson().extractingPath("$.firestore").isEqualTo("DOWN");
  }

  @Test
  void deniesEveryOtherRouteWithAProblemDetail() {
    MvcTestResult result = mvc.get().uri("/v1/me").header("traceparent", TRACEPARENT).exchange();

    assertThat(result).hasStatus(HttpStatus.UNAUTHORIZED);
    assertThat(result).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
    assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("UNAUTHENTICATED");
    assertThat(result)
        .bodyJson()
        .extractingPath("$.type")
        .isEqualTo("urn:subdoc:problem:unauthenticated");
    assertThat(result).bodyJson().extractingPath("$.status").isEqualTo(401);
    assertThat(result)
        .bodyJson()
        .extractingPath("$.title")
        .isEqualTo("Sessão expirada ou inválida");
    assertThat(result)
        .bodyJson()
        .extractingPath("$.trace_id")
        .isEqualTo("4bf92f3577b34da6a3ce929d0e0e4736");
  }

  @Test
  void writesAreDeniedEvenOnThePublicPath() {
    assertThat(mvc.post().uri("/v1/health").exchange()).hasStatus(HttpStatus.UNAUTHORIZED);
  }

  @TestConfiguration
  static class Fakes {

    @Bean
    AtomicBoolean databaseUp() {
      return new AtomicBoolean(true);
    }

    @Bean
    DatabaseProbe databaseProbe(AtomicBoolean databaseUp) {
      return databaseUp::get;
    }

    @Bean
    IdTokenVerifier idTokenVerifier() {
      return token -> {
        throw new DomainException(ProblemCode.UNAUTHENTICATED, "test: every token is invalid");
      };
    }

    @Bean
    ResolveCurrentUser resolveCurrentUser() {
      return new ResolveCurrentUser(
          new InMemoryIdentityStore(), new EmailDomainPolicy(Set.of("school.example"), Set.of()));
    }

    @Bean
    Clock clock() {
      return Clock.fixed(Instant.parse("2026-10-13T15:00:00.123Z"), ZoneId.of("America/Sao_Paulo"));
    }
  }
}
