package com.arturferreto.subdoc.substitution.domain;

import com.arturferreto.subdoc.academic.domain.LocalTimeRange;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

public record ClassSwap(
    Person teacher, LessonRef lesson, LocalDate date, List<TimeSlotSnapshot> timeSlots) {

  public ClassSwap {
    Objects.requireNonNull(teacher, "teacher");
    Objects.requireNonNull(lesson, "lesson");
    Objects.requireNonNull(date, "date");
    timeSlots = Substitution.checkedSlots(timeSlots);
  }

  public LocalTimeRange range() {
    return Substitution.rangeOf(timeSlots);
  }
}
