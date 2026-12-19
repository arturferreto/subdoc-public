package com.arturferreto.subdoc.achievement.domain;

import com.arturferreto.subdoc.academic.domain.LocalTimeRange;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import java.time.LocalDate;
import java.util.Objects;

public record UnlockingLesson(
    SubstitutionId substitutionId,
    LocalDate date,
    LocalTimeRange range,
    String subjectName,
    String className) {

  public UnlockingLesson {
    Objects.requireNonNull(substitutionId, "substitutionId");
    Objects.requireNonNull(date, "date");
    Objects.requireNonNull(range, "range");
    Objects.requireNonNull(subjectName, "subjectName");
    Objects.requireNonNull(className, "className");
  }
}
