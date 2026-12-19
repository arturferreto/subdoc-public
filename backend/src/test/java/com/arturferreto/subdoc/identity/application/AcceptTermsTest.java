package com.arturferreto.subdoc.identity.application;

import static com.arturferreto.subdoc.identity.domain.Emails.email;
import static org.assertj.core.api.Assertions.assertThat;

import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.TermsAcceptance;
import com.arturferreto.subdoc.identity.domain.User;
import com.arturferreto.subdoc.identity.domain.UserId;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class AcceptTermsTest {

  private static final Instant T1 = Instant.parse("2026-11-06T15:00:00Z");
  private static final Instant T2 = Instant.parse("2026-11-07T15:00:00Z");
  private static final Instant T3 = Instant.parse("2026-11-08T15:00:00Z");
  private static final UserId ID = new UserId("u1");
  private static final CurrentUser ACTOR = new CurrentUser(ID, Role.TEACHER, "ana@school.example");

  private final InMemoryIdentityStore store = new InMemoryIdentityStore();

  AcceptTermsTest() {
    store.add(User.create(ID, "Ana", email("ana@school.example"), Role.TEACHER, true, null, T1));
  }

  @Test
  void recordsTheLastAcceptanceAndItsHistory() {
    User user = accept("1.0", T1);

    assertThat(user.termsAcceptance()).isEqualTo(new TermsAcceptance("1.0", T1));
    assertThat(store.findUser(ID).orElseThrow().termsAcceptance())
        .isEqualTo(new TermsAcceptance("1.0", T1));
    assertThat(store.termsHistory()).containsExactly(new TermsAcceptance("1.0", T1));
  }

  @Test
  void repeatingTheLastVersionKeepsItsDateAndAddsNoHistory() {
    accept("1.0", T1);

    User again = accept("1.0", T2);

    assertThat(again.termsAcceptance()).isEqualTo(new TermsAcceptance("1.0", T1));
    assertThat(store.termsHistory()).hasSize(1);
  }

  @Test
  void theHistoryKeepsEveryAcceptanceAndTheUserOnlyTheLast() {
    accept("1.0", T1);
    accept("1.1", T2);
    User last = accept("1.0", T3);

    assertThat(last.termsAcceptance()).isEqualTo(new TermsAcceptance("1.0", T3));
    assertThat(store.termsHistory())
        .containsExactly(
            new TermsAcceptance("1.0", T1),
            new TermsAcceptance("1.1", T2),
            new TermsAcceptance("1.0", T3));
  }

  private User accept(String version, Instant at) {
    return new AcceptTerms(store, Clock.fixed(at, ZoneOffset.UTC)).accept(ACTOR, version);
  }
}
