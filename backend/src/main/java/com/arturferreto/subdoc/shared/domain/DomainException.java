package com.arturferreto.subdoc.shared.domain;

import java.util.List;
import java.util.Map;
import java.util.Objects;

public class DomainException extends RuntimeException {

  private final ProblemCode code;
  private final List<FieldViolation> violations;

  public DomainException(ProblemCode code, String message) {
    this(code, message, List.of());
  }

  public DomainException(ProblemCode code, String message, List<FieldViolation> violations) {
    super(message);
    this.code = Objects.requireNonNull(code, "code");
    this.violations = List.copyOf(violations);
  }

  public static DomainException invalid(List<FieldViolation> violations) {
    return new DomainException(
        ProblemCode.VALIDATION_ERROR, "The request has invalid fields", violations);
  }

  public static DomainException invalid(String field, FieldErrorCode code, String message) {
    return new DomainException(
        ProblemCode.VALIDATION_ERROR, message, List.of(new FieldViolation(field, code, message)));
  }

  public ProblemCode code() {
    return code;
  }

  public List<FieldViolation> violations() {
    return violations;
  }

  public Map<String, Object> extensions() {
    return Map.of();
  }
}
