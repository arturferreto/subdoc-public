package com.arturferreto.subdoc.academic.domain;

import java.util.Optional;

public record SubjectId(String value) {

  public SubjectId {
    RecordId.require(value, "subject");
  }

  public static Optional<SubjectId> parse(String value) {
    return RecordId.isValid(value) ? Optional.of(new SubjectId(value)) : Optional.empty();
  }

  @Override
  public String toString() {
    return value;
  }
}
