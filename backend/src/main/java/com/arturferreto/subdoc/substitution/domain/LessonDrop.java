package com.arturferreto.subdoc.substitution.domain;

import com.arturferreto.subdoc.identity.domain.UserId;
import java.util.Objects;

public record LessonDrop(
    LeaveLessonDrop kind, UserId teacherId, String teacherName, LessonProblem problem) {

  public LessonDrop {
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(teacherId, "teacherId");
    Objects.requireNonNull(problem, "problem");
  }
}
