package com.arturferreto.subdoc.identity.adapter.web;

import com.arturferreto.subdoc.identity.application.UpdateUser.UserPatch;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import tools.jackson.databind.JsonNode;

final class UserRequests {

  record CreateUserRequest(String name, String email, Role role, Boolean isActive) {}

  private UserRequests() {}

  static UserPatch patch(JsonNode body) {
    if (body == null || !body.isObject()) {
      throw DomainException.invalid(
          "body", FieldErrorCode.INVALID_FORMAT, "The body must be a JSON object");
    }
    List<FieldViolation> violations = new ArrayList<>();
    Optional<String> name = Optional.empty();
    Optional<Role> role = Optional.empty();
    Optional<Boolean> active = Optional.empty();
    for (Map.Entry<String, JsonNode> field : body.properties()) {
      JsonNode value = field.getValue();
      switch (field.getKey()) {
        case "name" -> {
          if (value.isString()) {
            name = Optional.of(value.stringValue());
          } else {
            violations.add(invalid("name", "The name must be a string"));
          }
        }
        case "role" -> {
          role = value.isString() ? role(value.stringValue()) : Optional.empty();
          if (role.isEmpty()) {
            violations.add(invalid("role", "The role must be TEACHER or ADMIN"));
          }
        }
        case "is_active" -> {
          if (value.isBoolean()) {
            active = Optional.of(value.booleanValue());
          } else {
            violations.add(invalid("is_active", "is_active must be a boolean"));
          }
        }
        default ->
            violations.add(
                new FieldViolation(field.getKey(), FieldErrorCode.UNKNOWN_FIELD, "Unknown field"));
      }
    }
    if (!violations.isEmpty()) {
      throw DomainException.invalid(violations);
    }
    return new UserPatch(name, role, active);
  }

  static UserId userId(String value) {
    return UserId.parse(value)
        .orElseThrow(() -> new DomainException(ProblemCode.NOT_FOUND, "The user does not exist"));
  }

  private static Optional<Role> role(String value) {
    for (Role role : Role.values()) {
      if (role.name().equals(value)) {
        return Optional.of(role);
      }
    }
    return Optional.empty();
  }

  private static FieldViolation invalid(String field, String message) {
    return new FieldViolation(field, FieldErrorCode.INVALID_VALUE, message);
  }
}
