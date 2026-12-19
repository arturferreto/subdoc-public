package com.arturferreto.subdoc.shared.domain;

import java.util.Objects;

public record FieldViolation(String field, FieldErrorCode code, String message) {

  public FieldViolation {
    Objects.requireNonNull(field, "field");
    Objects.requireNonNull(code, "code");
    Objects.requireNonNull(message, "message");
  }
}
