package com.arturferreto.subdoc.academic.domain;

import com.arturferreto.subdoc.identity.domain.UserId;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public record GridLock(String id, List<Entry> entries) {

  public record Entry(
      TeachingScheduleId teachingScheduleId,
      UserId teacherId,
      LocalTimeRange range,
      LocalDate validFrom,
      LocalDate validUntil) {

    public Entry {
      Objects.requireNonNull(teachingScheduleId, "teachingScheduleId");
      Objects.requireNonNull(teacherId, "teacherId");
      Objects.requireNonNull(range, "range");
    }

    public boolean overlaps(Entry other) {
      return range.overlaps(other.range)
          && (validUntil == null || other.validFrom == null || !other.validFrom.isAfter(validUntil))
          && (other.validUntil == null
              || validFrom == null
              || !validFrom.isAfter(other.validUntil));
    }
  }

  public GridLock {
    Objects.requireNonNull(id, "id");
    entries = List.copyOf(entries);
  }

  public static GridLock empty(String id) {
    return new GridLock(id, List.of());
  }

  public static String teacherLockId(UserId teacherId, DayOfWeek weekday) {
    return "teacher_" + teacherId.value() + "_" + weekday.name();
  }

  public static String classLockId(ClassId classId, DayOfWeek weekday) {
    return "class_" + classId.value() + "_" + weekday.name();
  }

  public List<Entry> overlapping(Entry entry) {
    return entries.stream()
        .filter(other -> !other.teachingScheduleId().equals(entry.teachingScheduleId()))
        .filter(entry::overlaps)
        .toList();
  }

  public GridLock with(Entry entry) {
    List<Entry> next = new ArrayList<>(without(entry.teachingScheduleId()).entries);
    next.add(entry);
    return new GridLock(id, next);
  }

  public GridLock without(TeachingScheduleId lessonId) {
    return new GridLock(
        id, entries.stream().filter(e -> !e.teachingScheduleId().equals(lessonId)).toList());
  }
}
