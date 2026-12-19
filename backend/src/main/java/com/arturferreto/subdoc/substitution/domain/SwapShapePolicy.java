package com.arturferreto.subdoc.substitution.domain;

import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

public final class SwapShapePolicy {

  public static final int MAX_DAYS_AFTER = 27;

  private SwapShapePolicy() {}

  public static List<FieldViolation> violations(
      LessonRef lesson, LocalDate date, List<TimeSlotSnapshot> timeSlots, ClassSwap swap) {
    List<FieldViolation> violations = new ArrayList<>();
    if (!swap.lesson().classId().equals(lesson.classId())) {
      violations.add(
          violation(
              "class_swap.swap_subject_offering_id",
              FieldErrorCode.SWAP_DIFFERENT_CLASS,
              "The swap lesson is of another class"));
    }
    if (swap.timeSlots().size() > timeSlots.size()) {
      violations.add(
          violation(
              "class_swap.swap_time_slot_ids",
              FieldErrorCode.SWAP_TOO_MANY_TIME_SLOTS,
              "More time slots than the original lesson"));
    }
    if (swap.date().isBefore(date)) {
      violations.add(
          violation(
              "class_swap.swap_date",
              FieldErrorCode.SWAP_DATE_BEFORE_ORIGINAL,
              "The swap date is before the original one"));
    } else if (swap.date().isAfter(date.plusDays(MAX_DAYS_AFTER))) {
      violations.add(
          violation(
              "class_swap.swap_date",
              FieldErrorCode.SWAP_DATE_TOO_FAR,
              "The swap date is more than 27 days after the original one"));
    } else if (swap.date().equals(date)
        && swap.timeSlots().stream()
            .anyMatch(s -> timeSlots.stream().anyMatch(o -> o.range().overlaps(s.range())))) {
      violations.add(
          violation(
              "class_swap.swap_time_slot_ids",
              FieldErrorCode.SWAP_OVERLAPS_ORIGINAL,
              "On the same day the swap lesson overlaps the original one"));
    }
    return violations;
  }

  public static DomainException rejected(List<FieldViolation> violations) {
    return new DomainException(
        ProblemCode.SWAP_RULE_VIOLATION, "The swap side breaks the rules of M-03", violations);
  }

  private static FieldViolation violation(String field, FieldErrorCode code, String message) {
    return new FieldViolation(field, code, message);
  }
}
