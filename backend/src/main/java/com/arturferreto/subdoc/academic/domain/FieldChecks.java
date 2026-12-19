package com.arturferreto.subdoc.academic.domain;

import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.shared.domain.Texts;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

final class FieldChecks {

  private static final Pattern TIME = Pattern.compile("([01][0-9]|2[0-3]):[0-5][0-9]");

  private final List<FieldViolation> violations = new ArrayList<>();

  String text(String field, String value, int maxLength) {
    String stripped = value == null ? "" : Texts.strip(value);
    int length = stripped.codePointCount(0, stripped.length());
    if (length == 0) {
      add(field, FieldErrorCode.REQUIRED, field + " is required");
      return null;
    }
    if (length > maxLength) {
      add(
          field,
          FieldErrorCode.MAX_LENGTH,
          field + " must have at most " + maxLength + " characters");
      return null;
    }
    return stripped;
  }

  Integer between(String field, Integer value, int min, int max) {
    if (value == null) {
      add(field, FieldErrorCode.REQUIRED, field + " is required");
      return null;
    }
    if (value < min || value > max) {
      add(field, FieldErrorCode.INVALID_VALUE, field + " must be between " + min + " and " + max);
      return null;
    }
    return value;
  }

  LocalDate date(String field, String value) {
    if (value == null) {
      add(field, FieldErrorCode.REQUIRED, field + " is required");
      return null;
    }
    try {
      return LocalDate.parse(value);
    } catch (DateTimeParseException e) {
      add(field, FieldErrorCode.INVALID_FORMAT, field + " must be YYYY-MM-DD");
      return null;
    }
  }

  LocalDate optionalDate(String field, String value) {
    return value == null ? null : date(field, value);
  }

  LocalTime time(String field, String value) {
    if (value == null) {
      add(field, FieldErrorCode.REQUIRED, field + " is required");
      return null;
    }
    if (!TIME.matcher(value).matches()) {
      add(field, FieldErrorCode.INVALID_FORMAT, field + " must be HH:mm");
      return null;
    }
    return LocalTime.parse(value);
  }

  <E extends Enum<E>> E choice(String field, String value, Class<E> type) {
    if (value == null) {
      add(field, FieldErrorCode.REQUIRED, field + " is required");
      return null;
    }
    for (E constant : type.getEnumConstants()) {
      if (constant.name().equals(value)) {
        return constant;
      }
    }
    add(field, FieldErrorCode.INVALID_VALUE, field + " is not a known value");
    return null;
  }

  boolean hasViolations() {
    return !violations.isEmpty();
  }

  void add(String field, FieldErrorCode code, String message) {
    violations.add(new FieldViolation(field, code, message));
  }

  void validated() {
    if (!violations.isEmpty()) {
      throw DomainException.invalid(violations);
    }
  }
}
