package com.arturferreto.subdoc.platform.web.problem;

import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import java.util.List;
import org.springframework.http.converter.HttpMessageNotReadableException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.exc.InvalidFormatException;
import tools.jackson.databind.exc.MismatchedInputException;
import tools.jackson.databind.exc.UnrecognizedPropertyException;

final class BodyViolations {

  static final String BODY = "body";

  private BodyViolations() {}

  static List<FieldViolation> of(HttpMessageNotReadableException ex) {
    Throwable cause = ex.getMostSpecificCause();
    if (cause instanceof UnrecognizedPropertyException unknown) {
      return List.of(
          new FieldViolation(field(unknown), FieldErrorCode.UNKNOWN_FIELD, "Unknown field"));
    }
    if (cause instanceof InvalidFormatException || cause instanceof MismatchedInputException) {
      JacksonException mismatch = (JacksonException) cause;
      String field = field(mismatch);
      if (!field.equals(BODY)) {
        return List.of(
            new FieldViolation(field, FieldErrorCode.INVALID_VALUE, "Invalid value for the field"));
      }
    }
    return List.of(
        new FieldViolation(BODY, FieldErrorCode.INVALID_FORMAT, "The body is not valid JSON"));
  }

  private static String field(JacksonException ex) {
    StringBuilder path = new StringBuilder();
    for (JacksonException.Reference reference : ex.getPath()) {
      if (reference.getPropertyName() != null) {
        if (!path.isEmpty()) {
          path.append('.');
        }
        path.append(reference.getPropertyName());
      } else if (reference.getIndex() >= 0) {
        path.append('[').append(reference.getIndex()).append(']');
      }
    }
    return path.isEmpty() ? BODY : path.toString();
  }
}
