package com.arturferreto.subdoc.substitution.domain;

import java.time.Instant;
import java.util.Objects;

public record Reopening(Instant at, Person by) {

  public Reopening {
    Objects.requireNonNull(at, "at");
    Objects.requireNonNull(by, "by");
  }
}
