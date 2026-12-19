package com.arturferreto.subdoc.academic.domain;

import com.arturferreto.subdoc.identity.domain.UserId;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Objects;

public record ScheduleConflict(
    Side side,
    TeachingScheduleId conflictingTeachingScheduleId,
    UserId teacherId,
    String teacherName,
    ClassId classId,
    String className,
    String subjectName,
    DayOfWeek weekday,
    String timeSlotName,
    LocalTimeRange range,
    LocalDate validFrom,
    LocalDate validUntil) {

  public enum Side {
    TEACHER,
    CLASS
  }

  public ScheduleConflict {
    Objects.requireNonNull(side, "side");
    Objects.requireNonNull(conflictingTeachingScheduleId, "conflictingTeachingScheduleId");
    Objects.requireNonNull(weekday, "weekday");
    Objects.requireNonNull(range, "range");
  }
}
