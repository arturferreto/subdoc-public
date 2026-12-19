package com.arturferreto.subdoc.academic.domain;

import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.Patch;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Objects;

public record TeachingSchedule(
    TeachingScheduleId id,
    UserId teacherId,
    SubjectOfferingId subjectOfferingId,
    TimeSlotId timeSlotId,
    DayOfWeek weekday,
    LocalDate validFrom,
    LocalDate validUntil,
    ClassId classId,
    CourseId courseId,
    SubjectId subjectId,
    LocalTimeRange range,
    RecordAudit audit) {

  public TeachingSchedule {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(teacherId, "teacherId");
    Objects.requireNonNull(subjectOfferingId, "subjectOfferingId");
    Objects.requireNonNull(timeSlotId, "timeSlotId");
    Objects.requireNonNull(weekday, "weekday");
    Objects.requireNonNull(classId, "classId");
    Objects.requireNonNull(courseId, "courseId");
    Objects.requireNonNull(subjectId, "subjectId");
    Objects.requireNonNull(range, "range");
    Objects.requireNonNull(audit, "audit");
  }

  public static TeachingSchedule create(
      TeachingScheduleId id,
      Teacher teacher,
      SubjectOffering offering,
      TimeSlot timeSlot,
      String weekday,
      String validFrom,
      String validUntil,
      UserId by,
      Instant now) {
    FieldChecks checks = new FieldChecks();
    DayOfWeek checkedWeekday = checks.choice("weekday", weekday, DayOfWeek.class);
    if (checkedWeekday == DayOfWeek.SATURDAY || checkedWeekday == DayOfWeek.SUNDAY) {
      checks.add("weekday", FieldErrorCode.INVALID_VALUE, "Lessons are from Monday to Friday");
      checkedWeekday = null;
    }
    LocalDate from = checks.optionalDate("valid_from", validFrom);
    LocalDate until = checks.optionalDate("valid_until", validUntil);
    checkValidity(checks, from, until);
    checks.validated();
    requireActiveReferences(teacher, offering, timeSlot);
    return new TeachingSchedule(
        id,
        teacher.id(),
        offering.id(),
        timeSlot.id(),
        checkedWeekday,
        from,
        until,
        offering.classId(),
        offering.courseId(),
        offering.subjectId(),
        timeSlot.range(),
        RecordAudit.created(by, now));
  }

  public TeachingSchedule edit(
      Patch<String> newValidFrom,
      Patch<String> newValidUntil,
      Patch<Boolean> newActive,
      UserId by,
      Instant now) {
    FieldChecks checks = new FieldChecks();
    LocalDate from =
        newValidFrom.present()
            ? checks.optionalDate("valid_from", newValidFrom.value())
            : validFrom;
    LocalDate until =
        newValidUntil.present()
            ? checks.optionalDate("valid_until", newValidUntil.value())
            : validUntil;
    checkValidity(checks, from, until);
    checks.validated();
    boolean editedActive = newActive.orElse(active());
    if (Objects.equals(from, validFrom)
        && Objects.equals(until, validUntil)
        && editedActive == active()) {
      return this;
    }
    return new TeachingSchedule(
        id,
        teacherId,
        subjectOfferingId,
        timeSlotId,
        weekday,
        from,
        until,
        classId,
        courseId,
        subjectId,
        range,
        audit.edited(editedActive, by, now));
  }

  public static void requireActiveReferences(
      Teacher teacher, SubjectOffering offering, TimeSlot timeSlot) {
    if (!teacher.active()) {
      throw new DomainException(ProblemCode.INACTIVE_REFERENCE, "The teacher is inactive");
    }
    if (!offering.active()) {
      throw new DomainException(ProblemCode.INACTIVE_REFERENCE, "The offering is inactive");
    }
    if (!timeSlot.active()) {
      throw new DomainException(ProblemCode.INACTIVE_REFERENCE, "The time slot is inactive");
    }
  }

  public boolean validOn(LocalDate date) {
    return (validFrom == null || !date.isBefore(validFrom))
        && (validUntil == null || !date.isAfter(validUntil));
  }

  public GridLock.Entry lockEntry() {
    return new GridLock.Entry(id, teacherId, range, validFrom, validUntil);
  }

  public static String startOf(String weekday, String validFrom) {
    FieldChecks checks = new FieldChecks();
    DayOfWeek checkedWeekday = checks.choice("weekday", weekday, DayOfWeek.class);
    LocalDate from = checks.optionalDate("valid_from", validFrom);
    checks.validated();
    return checkedWeekday + "|" + from;
  }

  public String start() {
    return weekday + "|" + validFrom;
  }

  public boolean active() {
    return audit.active();
  }

  private static void checkValidity(FieldChecks checks, LocalDate from, LocalDate until) {
    if (from != null && until != null && until.isBefore(from)) {
      checks.add(
          "valid_until", FieldErrorCode.START_NOT_BEFORE_END, "The validity ends before it begins");
    }
  }
}
