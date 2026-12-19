package com.arturferreto.subdoc.identity.adapter.web;

import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.User;
import com.arturferreto.subdoc.identity.domain.UserId;
import java.time.Instant;

public record UserResponse(
    String id,
    String name,
    String email,
    Role role,
    boolean isActive,
    String photoUrl,
    String createdById,
    Instant createdAt,
    Instant updatedAt,
    Instant lastLoginAt,
    long version) {

  static UserResponse of(User user) {
    return new UserResponse(
        user.id().value(),
        user.name(),
        user.email().value(),
        user.role(),
        user.active(),
        user.photoUrl(),
        value(user.createdById()),
        user.createdAt(),
        user.updatedAt(),
        user.lastLoginAt(),
        user.version());
  }

  private static String value(UserId id) {
    return id == null ? null : id.value();
  }
}
