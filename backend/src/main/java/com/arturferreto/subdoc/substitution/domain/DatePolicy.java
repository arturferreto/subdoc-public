package com.arturferreto.subdoc.substitution.domain;

import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

public final class DatePolicy {

  private final Clock clock;

  public DatePolicy(Clock clock) {
    this.clock = clock;
  }

  public LocalDate today() {
    return LocalDate.now(clock);
  }

  public void requireNotPast(String field, LocalDate date) {
    if (date.isBefore(today())) {
      throw new DomainException(
          ProblemCode.DATE_IN_PAST,
          "The date is before today",
          List.of(new FieldViolation(field, FieldErrorCode.DATE_IN_PAST, "Before today")));
    }
  }
}
