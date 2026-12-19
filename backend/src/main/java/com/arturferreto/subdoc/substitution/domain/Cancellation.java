package com.arturferreto.subdoc.substitution.domain;

import java.time.Instant;
import java.util.Objects;

public record Cancellation(Instant at, Person by, String reason, boolean requesterDeactivated) {

  public Cancellation {
    Objects.requireNonNull(at, "at");
    if (!requesterDeactivated) {
      Objects.requireNonNull(reason, "reason");
    }
  }

  public Cancellation(Instant at, Person by, String reason) {
    this(at, by, reason, false);
  }
}
