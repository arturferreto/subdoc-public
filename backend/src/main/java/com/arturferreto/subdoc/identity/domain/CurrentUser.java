package com.arturferreto.subdoc.identity.domain;

import java.util.Objects;

public record CurrentUser(UserId id, Role role, String email) {

  public CurrentUser {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(role, "role");
    Objects.requireNonNull(email, "email");
  }

  public boolean isAdmin() {
    return role == Role.ADMIN;
  }
}
