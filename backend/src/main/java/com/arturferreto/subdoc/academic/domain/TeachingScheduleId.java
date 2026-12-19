package com.arturferreto.subdoc.academic.domain;

import java.util.Optional;

public record TeachingScheduleId(String value) {

  public TeachingScheduleId {
    RecordId.require(value, "teaching schedule");
  }

  public static Optional<TeachingScheduleId> parse(String value) {
    return RecordId.isValid(value) ? Optional.of(new TeachingScheduleId(value)) : Optional.empty();
  }

  @Override
  public String toString() {
    return value;
  }
}
