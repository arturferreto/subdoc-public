package com.arturferreto.subdoc.substitution.domain;

import com.arturferreto.subdoc.academic.domain.ClassId;
import com.arturferreto.subdoc.identity.domain.UserId;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public record ScheduleLock(
    String id, Kind kind, String ownerId, LocalDate date, List<LockEntry> entries) {

  public enum Kind {
    TEACHER,
    CLASS
  }

  public ScheduleLock {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(ownerId, "ownerId");
    Objects.requireNonNull(date, "date");
    entries = List.copyOf(entries);
  }

  public static String teacherLockId(UserId teacherId, LocalDate date) {
    return "teacher_" + teacherId.value() + "_" + date;
  }

  public static String classLockId(ClassId classId, LocalDate date) {
    return "class_" + classId.value() + "_" + date;
  }

  public static ScheduleLock forTeacher(UserId teacherId, LocalDate date) {
    return new ScheduleLock(
        teacherLockId(teacherId, date), Kind.TEACHER, teacherId.value(), date, List.of());
  }

  public static ScheduleLock forClass(ClassId classId, LocalDate date) {
    return new ScheduleLock(
        classLockId(classId, date), Kind.CLASS, classId.value(), date, List.of());
  }

  public List<LockEntry> othersThan(SubstitutionId substitutionId) {
    return entries.stream().filter(e -> !e.substitutionId().equals(substitutionId)).toList();
  }

  public ScheduleLock holding(Substitution substitution) {
    List<LockEntry> next = new ArrayList<>(othersThan(substitution.id()));
    substitution.lockEntries().stream()
        .filter(entry -> substitution.lockIdOf(entry).equals(id))
        .map(entry -> entry.relyingOn(AvailabilityReleasePolicy.reliesOn(entry, this)))
        .forEach(next::add);
    return new ScheduleLock(id, kind, ownerId, date, next);
  }

  public ScheduleLock forgetting(SubstitutionId swap) {
    return new ScheduleLock(
        id,
        kind,
        ownerId,
        date,
        entries.stream()
            .map(entry -> swap.equals(entry.reliesOnId()) ? entry.relyingOn(null) : entry)
            .toList());
  }

  public ScheduleLock releasing(SubstitutionId substitutionId) {
    return new ScheduleLock(id, kind, ownerId, date, othersThan(substitutionId));
  }
}
