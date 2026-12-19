package com.arturferreto.subdoc.substitution.domain;

import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.Texts;

public final class Reason {

  public static final int MAX_LENGTH = 1000;

  private Reason() {}

  public static String of(String field, String raw) {
    String value = raw == null ? "" : Texts.strip(raw);
    if (value.isEmpty()) {
      throw DomainException.invalid(field, FieldErrorCode.REQUIRED, field + " is required");
    }
    if (value.codePointCount(0, value.length()) > MAX_LENGTH) {
      throw DomainException.invalid(field, FieldErrorCode.MAX_LENGTH, "At most 1000 characters");
    }
    return value;
  }
}
