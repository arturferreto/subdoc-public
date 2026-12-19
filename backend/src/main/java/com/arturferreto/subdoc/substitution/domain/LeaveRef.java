package com.arturferreto.subdoc.substitution.domain;

import java.time.LocalDate;
import java.util.Objects;

public record LeaveRef(String id, LocalDate startDate, LocalDate endDate) {

  public LeaveRef {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(startDate, "startDate");
    Objects.requireNonNull(endDate, "endDate");
  }
}
