package com.arturferreto.subdoc.identity.domain;

import java.util.Objects;

public final class InstitutionalEmail {

  private final String value;

  InstitutionalEmail(String value) {
    this.value = Objects.requireNonNull(value, "value");
  }

  public String value() {
    return value;
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof InstitutionalEmail email && email.value.equals(value);
  }

  @Override
  public int hashCode() {
    return value.hashCode();
  }

  @Override
  public String toString() {
    return value;
  }
}
