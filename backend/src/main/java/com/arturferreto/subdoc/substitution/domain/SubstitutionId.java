package com.arturferreto.subdoc.substitution.domain;

import java.util.Optional;
import java.util.regex.Pattern;

public record SubstitutionId(String value) {

  private static final Pattern VALID = Pattern.compile("[A-Za-z0-9_-]{1,64}");

  public SubstitutionId {
    if (value == null || !VALID.matcher(value).matches()) {
      throw new IllegalArgumentException("Invalid substitution id");
    }
  }

  public static Optional<SubstitutionId> parse(String value) {
    return value != null && VALID.matcher(value).matches()
        ? Optional.of(new SubstitutionId(value))
        : Optional.empty();
  }

  @Override
  public String toString() {
    return value;
  }
}
