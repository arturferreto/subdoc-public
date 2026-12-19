package com.arturferreto.subdoc.academic.domain;

import java.util.Optional;

public record CourseId(String value) {

  public CourseId {
    RecordId.require(value, "course");
  }

  public static Optional<CourseId> parse(String value) {
    return RecordId.isValid(value) ? Optional.of(new CourseId(value)) : Optional.empty();
  }

  @Override
  public String toString() {
    return value;
  }
}
