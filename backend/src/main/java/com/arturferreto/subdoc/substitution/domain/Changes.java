package com.arturferreto.subdoc.substitution.domain;

import com.arturferreto.subdoc.shared.domain.Patch;
import java.time.LocalDate;
import java.util.List;

public record Changes(
    LessonRef lesson,
    LocalDate date,
    List<TimeSlotSnapshot> timeSlots,
    Justification justification,
    Patch<Person> substitute,
    SubstitutionType type,
    Patch<ClassSwap> classSwap) {

  public Changes {
    timeSlots = timeSlots == null ? null : List.copyOf(timeSlots);
    substitute = substitute == null ? Patch.absent() : substitute;
    classSwap = classSwap == null ? Patch.absent() : classSwap;
  }

  public Changes(
      LessonRef lesson,
      LocalDate date,
      List<TimeSlotSnapshot> timeSlots,
      Justification justification,
      Patch<Person> substitute) {
    this(lesson, date, timeSlots, justification, substitute, null, Patch.absent());
  }

  public Changes(
      LessonRef lesson,
      LocalDate date,
      List<TimeSlotSnapshot> timeSlots,
      Justification justification) {
    this(lesson, date, timeSlots, justification, Patch.absent());
  }
}
