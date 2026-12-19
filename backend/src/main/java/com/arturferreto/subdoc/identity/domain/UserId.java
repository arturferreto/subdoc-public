package com.arturferreto.subdoc.identity.domain;

import java.util.Optional;
import java.util.regex.Pattern;

public record UserId(String value) {

  private static final Pattern VALID = Pattern.compile("[A-Za-z0-9_-]{1,64}");

  public UserId {
    if (value == null || !VALID.matcher(value).matches()) {
      throw new IllegalArgumentException("Invalid user id");
    }
  }

  public static Optional<UserId> parse(String value) {
    return value != null && VALID.matcher(value).matches()
        ? Optional.of(new UserId(value))
        : Optional.empty();
  }

  @Override
  public String toString() {
    return value;
  }
}
