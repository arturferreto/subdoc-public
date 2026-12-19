package com.arturferreto.subdoc.substitution.domain;

import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CAMPUS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class DatePolicyTest {

  private static DatePolicy at(String instant) {
    return new DatePolicy(Clock.fixed(Instant.parse(instant), CAMPUS));
  }

  @Test
  void todayIsAllowedEvenAfterTheLessons() {
    DatePolicy policy = at("2026-10-15T02:59:00Z");

    assertThatCode(() -> policy.requireNotPast("substitution_date", LocalDate.parse("2026-10-14")))
        .doesNotThrowAnyException();
  }

  @Test
  void yesterdayIsInThePastFromMidnightInSaoPaulo() {
    DatePolicy policy = at("2026-10-15T03:01:00Z");

    assertThatThrownBy(
            () -> policy.requireNotPast("substitution_date", LocalDate.parse("2026-10-14")))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> {
              assertThat(ex.code()).isEqualTo(ProblemCode.DATE_IN_PAST);
              assertThat(ex.violations())
                  .extracting(FieldViolation::field, FieldViolation::code)
                  .containsExactly(tuple("substitution_date", FieldErrorCode.DATE_IN_PAST));
            });
    assertThat(policy.today()).isEqualTo(LocalDate.parse("2026-10-15"));
  }
}
