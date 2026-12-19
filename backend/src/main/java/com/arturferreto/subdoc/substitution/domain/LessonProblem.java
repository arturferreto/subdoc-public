package com.arturferreto.subdoc.substitution.domain;

import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public record LessonProblem(
    ProblemCode code, List<Map<String, Object>> conflicts, List<FieldViolation> errors) {

  public LessonProblem {
    Objects.requireNonNull(code, "code");
    conflicts = List.copyOf(conflicts);
    errors = List.copyOf(errors);
  }

  @SuppressWarnings("unchecked")
  public static LessonProblem of(DomainException e) {
    Object conflicts = e.extensions().get("conflicts");
    return new LessonProblem(
        e.code(),
        conflicts == null ? List.of() : (List<Map<String, Object>>) conflicts,
        e.violations());
  }
}
