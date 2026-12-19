package com.arturferreto.subdoc.academic.domain;

import java.util.Optional;

public record TimeSlotId(String value) {

  public TimeSlotId {
    RecordId.require(value, "time slot");
  }

  public static Optional<TimeSlotId> parse(String value) {
    return RecordId.isValid(value) ? Optional.of(new TimeSlotId(value)) : Optional.empty();
  }

  @Override
  public String toString() {
    return value;
  }
}
