package com.arturferreto.subdoc.substitution.domain;

import com.arturferreto.subdoc.identity.domain.UserId;
import java.util.Objects;

public record Person(UserId id, String name) {

  public Person {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(name, "name");
  }
}
