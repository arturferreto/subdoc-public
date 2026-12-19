package com.arturferreto.subdoc.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import org.junit.jupiter.api.Test;

class VerifiedIdentityTest {

  @Test
  void acceptsAVerifiedGoogleAccount() {
    VerifiedIdentity identity = google("ana@school.example", true);

    identity.requireVerifiedGoogleAccount();

    assertThat(identity.appUserId()).contains(new UserId("u1"));
  }

  @Test
  void refusesAnotherSignInProvider() {
    VerifiedIdentity password =
        new VerifiedIdentity("uid", "ana@school.example", true, "password", null, null);

    assertUnauthenticated(password);
  }

  @Test
  void refusesAnUnverifiedEmail() {
    assertUnauthenticated(google("ana@school.example", false));
  }

  @Test
  void refusesATokenWithoutEmail() {
    assertUnauthenticated(google(null, true));
  }

  @Test
  void ignoresAMalformedAppUserIdClaim() {
    VerifiedIdentity identity =
        new VerifiedIdentity("uid", "ana@school.example", true, "google.com", "../x", null);

    assertThat(identity.appUserId()).isEmpty();
  }

  private static VerifiedIdentity google(String email, boolean verified) {
    return new VerifiedIdentity("uid", email, verified, "google.com", "u1", null);
  }

  private static void assertUnauthenticated(VerifiedIdentity identity) {
    assertThatThrownBy(identity::requireVerifiedGoogleAccount)
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> assertThat(ex.code()).isEqualTo(ProblemCode.UNAUTHENTICATED));
  }
}
