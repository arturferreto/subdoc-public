package com.arturferreto.subdoc.substitution.domain;

import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.Texts;
import java.util.Objects;

public record Justification(String value) {

  public static final int MAX_LENGTH = 255;

  public Justification {
    Objects.requireNonNull(value, "value");
  }

  public static Justification of(String raw) {
    String value = raw == null ? "" : Texts.strip(raw);
    if (value.isEmpty()) {
      throw DomainException.invalid(
          "justification", FieldErrorCode.REQUIRED, "justification is required");
    }
    if (value.codePointCount(0, value.length()) > MAX_LENGTH) {
      throw DomainException.invalid(
          "justification", FieldErrorCode.MAX_LENGTH, "At most 255 characters");
    }
    return new Justification(value);
  }
}
