package com.arturferreto.subdoc.platform.web;

import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.shared.domain.Patch;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import tools.jackson.databind.JsonNode;

public final class MergePatch {

  private final JsonNode body;

  private final String prefix;

  private final List<FieldViolation> violations;

  private MergePatch(JsonNode body, String prefix, List<FieldViolation> violations) {
    this.body = body;
    this.prefix = prefix;
    this.violations = violations;
  }

  public static MergePatch of(JsonNode body, Set<String> fields) {
    if (body == null || !body.isObject()) {
      throw DomainException.invalid(
          "body", FieldErrorCode.INVALID_FORMAT, "The body must be a JSON object");
    }
    return new MergePatch(body, "", new ArrayList<>()).known(fields);
  }

  private MergePatch known(Set<String> fields) {
    for (Map.Entry<String, JsonNode> field : body.properties()) {
      if (!fields.contains(field.getKey())) {
        violations.add(
            new FieldViolation(
                prefix + field.getKey(), FieldErrorCode.UNKNOWN_FIELD, "Unknown field"));
      }
    }
    return this;
  }

  public Patch<MergePatch> object(String field, Set<String> fields) {
    JsonNode value = body.get(field);
    if (value == null) {
      return Patch.absent();
    }
    if (value.isNull()) {
      return Patch.of(null);
    }
    if (value.isObject()) {
      return Patch.of(new MergePatch(value, prefix + field + ".", violations).known(fields));
    }
    return invalid(field, "must be an object");
  }

  public MergePatch required(String... fields) {
    for (String field : fields) {
      if (!body.has(field)) {
        violations.add(
            new FieldViolation(
                prefix + field, FieldErrorCode.REQUIRED, prefix + field + " is required"));
      }
    }
    return this;
  }

  public Patch<String> text(String field) {
    JsonNode value = body.get(field);
    if (value == null) {
      return Patch.absent();
    }
    if (value.isNull()) {
      return Patch.of(null);
    }
    if (value.isString()) {
      return Patch.of(value.stringValue());
    }
    return invalid(field, "must be a string");
  }

  public Patch<Integer> integer(String field) {
    JsonNode value = body.get(field);
    if (value == null) {
      return Patch.absent();
    }
    if (value.isNull()) {
      return Patch.of(null);
    }
    if (value.isIntegralNumber() && value.canConvertToInt()) {
      return Patch.of(value.intValue());
    }
    return invalid(field, "must be an integer");
  }

  public Patch<List<String>> texts(String field) {
    JsonNode value = body.get(field);
    if (value == null) {
      return Patch.absent();
    }
    if (value.isNull()) {
      return Patch.of(null);
    }
    if (value.isArray() && value.valueStream().allMatch(JsonNode::isString)) {
      return Patch.of(value.valueStream().map(JsonNode::stringValue).toList());
    }
    return invalid(field, "must be a list of strings");
  }

  public boolean sent(String field) {
    return body.has(field) && !body.get(field).isNull();
  }

  public Patch<Boolean> flag(String field) {
    JsonNode value = body.get(field);
    if (value == null) {
      return Patch.absent();
    }
    if (value.isBoolean()) {
      return Patch.of(value.booleanValue());
    }
    return invalid(field, "must be a boolean");
  }

  public void validated() {
    if (!violations.isEmpty()) {
      throw DomainException.invalid(violations);
    }
  }

  private <T> Patch<T> invalid(String field, String message) {
    violations.add(
        new FieldViolation(
            prefix + field, FieldErrorCode.INVALID_VALUE, prefix + field + " " + message));
    return Patch.absent();
  }
}
