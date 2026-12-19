package com.arturferreto.subdoc.academic.domain;

import java.util.Optional;

public record ClassId(String value) {

  public ClassId {
    RecordId.require(value, "class");
  }

  public static Optional<ClassId> parse(String value) {
    return RecordId.isValid(value) ? Optional.of(new ClassId(value)) : Optional.empty();
  }

  @Override
  public String toString() {
    return value;
  }
}
