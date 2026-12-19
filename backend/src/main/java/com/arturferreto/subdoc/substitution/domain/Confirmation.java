package com.arturferreto.subdoc.substitution.domain;

import java.time.Instant;
import java.util.Objects;

public record Confirmation(Instant at, Person by) {

  public Confirmation {
    Objects.requireNonNull(at, "at");
    Objects.requireNonNull(by, "by");
  }
}
