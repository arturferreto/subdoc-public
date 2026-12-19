package com.arturferreto.subdoc.substitution.domain;

import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.academic.domain.TeachingSchedule;
import com.arturferreto.subdoc.identity.domain.Role;
import java.time.LocalDate;
import java.util.Collection;

public final class SubstituteEligibility {

  private SubstituteEligibility() {}

  public static boolean canSubstitute(
      Teacher teacher, Collection<TeachingSchedule> lessons, LocalDate date) {
    return teacher.active()
        && (teacher.role() == Role.TEACHER
            || lessons.stream().anyMatch(lesson -> lesson.active() && lesson.validOn(date)));
  }
}
