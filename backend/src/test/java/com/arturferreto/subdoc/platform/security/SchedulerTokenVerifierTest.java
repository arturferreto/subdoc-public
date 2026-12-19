package com.arturferreto.subdoc.platform.security;

import static com.arturferreto.subdoc.support.SchedulerTokens.AUDIENCE;
import static com.arturferreto.subdoc.support.SchedulerTokens.GOOGLE;
import static com.arturferreto.subdoc.support.SchedulerTokens.INVOKER;
import static com.arturferreto.subdoc.support.SchedulerTokens.ISSUER;
import static com.arturferreto.subdoc.support.SchedulerTokens.token;
import static com.arturferreto.subdoc.support.SchedulerTokens.valid;
import static com.arturferreto.subdoc.support.SchedulerTokens.verifier;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import com.arturferreto.subdoc.support.SchedulerTokens;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class SchedulerTokenVerifierTest {

  private final SchedulerTokenVerifier verifier = verifier(INVOKER);

  private static void assertCode(ThrowingCallable call, ProblemCode code) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(DomainException.class, e -> assertThat(e.code()).isEqualTo(code));
  }

  @Test
  void theIssuerOfTheApiIsGoogle() {
    assertThat(SchedulerTokenVerifier.GOOGLE_ISSUER).isEqualTo(ISSUER);
  }

  @Test
  void theSchedulersTokenForThisServiceIsAccepted() {
    assertThatCode(() -> verifier.verify(valid(INVOKER))).doesNotThrowAnyException();
  }

  @Test
  void aTokenNotSignedByGoogleOrNotForThisServiceIsUnauthenticated() {
    Instant later = Instant.now().plus(Duration.ofMinutes(50));

    assertCode(
        () -> verifier.verify(token(SchedulerTokens.keys(), ISSUER, AUDIENCE, INVOKER, later)),
        ProblemCode.UNAUTHENTICATED);
    assertCode(
        () -> verifier.verify(token(GOOGLE, "https://evil.example", AUDIENCE, INVOKER, later)),
        ProblemCode.UNAUTHENTICATED);
    assertCode(
        () -> verifier.verify(token(GOOGLE, ISSUER, "https://other.example", INVOKER, later)),
        ProblemCode.UNAUTHENTICATED);
    assertCode(
        () ->
            verifier.verify(
                token(GOOGLE, ISSUER, AUDIENCE, INVOKER, Instant.now().minus(Duration.ofHours(1)))),
        ProblemCode.UNAUTHENTICATED);
    assertCode(() -> verifier.verify("not-a-token"), ProblemCode.UNAUTHENTICATED);
  }

  @Test
  void anotherAccountIsForbidden() {
    assertCode(
        () -> verifier.verify(valid("someone@project.iam.gserviceaccount.com")),
        ProblemCode.FORBIDDEN);
  }

  @Test
  void anEmailThatIsNotVerifiedIsForbidden() {
    Instant later = Instant.now().plus(Duration.ofMinutes(50));

    assertCode(
        () -> verifier.verify(token(GOOGLE, ISSUER, AUDIENCE, INVOKER, later, false)),
        ProblemCode.FORBIDDEN);
    assertCode(
        () -> verifier.verify(token(GOOGLE, ISSUER, AUDIENCE, INVOKER, later, null)),
        ProblemCode.FORBIDDEN);
  }

  @Test
  void aBlankAudienceOrInvokerRefusesEveryCallWhateverTheLibraryAccepts() {
    for (String blank : Arrays.asList(null, "", " ")) {
      assertCode(() -> verifier(blank, INVOKER).verify(valid(INVOKER)), ProblemCode.FORBIDDEN);
      assertCode(() -> verifier(AUDIENCE, blank).verify(valid(INVOKER)), ProblemCode.FORBIDDEN);
    }
  }
}
