package com.arturferreto.subdoc.academic.domain;

import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.Patch;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

public record CalendarEvent(
    CalendarEventId id,
    CalendarEventType type,
    LocalDate startDate,
    LocalDate endDate,
    String description,
    DayOfWeek followsWeekday,
    RecordAudit audit) {

  static final int DESCRIPTION_MAX_LENGTH = 120;
  static final int MIN_YEAR = 2000;
  static final int MAX_YEAR = 2100;
  private static final Set<DayOfWeek> SCHOOL_DAYS =
      EnumSet.range(DayOfWeek.MONDAY, DayOfWeek.FRIDAY);

  public CalendarEvent {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(startDate, "startDate");
    Objects.requireNonNull(endDate, "endDate");
    Objects.requireNonNull(description, "description");
    Objects.requireNonNull(audit, "audit");
  }

  public static CalendarEvent create(
      CalendarEventId id,
      String type,
      String startDate,
      String endDate,
      String description,
      String followsWeekday,
      UserId by,
      Instant now) {
    FieldChecks checks = new FieldChecks();
    CalendarEventType checkedType = checks.choice("type", type, CalendarEventType.class);
    LocalDate start = checks.date("start_date", startDate);
    LocalDate end = checks.date("end_date", endDate);
    String checkedDescription = checks.text("description", description, DESCRIPTION_MAX_LENGTH);
    DayOfWeek follows =
        checkedType == null ? null : checkShape(checks, checkedType, start, end, followsWeekday);
    checks.validated();
    return new CalendarEvent(
        id, checkedType, start, end, checkedDescription, follows, RecordAudit.created(by, now));
  }

  public CalendarEvent edit(
      Patch<String> newStartDate,
      Patch<String> newEndDate,
      Patch<String> newDescription,
      Patch<String> newFollowsWeekday,
      Patch<Boolean> newActive,
      UserId by,
      Instant now) {
    FieldChecks checks = new FieldChecks();
    LocalDate start =
        newStartDate.present() ? checks.date("start_date", newStartDate.value()) : startDate;
    LocalDate end = newEndDate.present() ? checks.date("end_date", newEndDate.value()) : endDate;
    String editedDescription =
        newDescription.present()
            ? checks.text("description", newDescription.value(), DESCRIPTION_MAX_LENGTH)
            : description;
    String follows =
        newFollowsWeekday.orElse(followsWeekday == null ? null : followsWeekday.name());
    DayOfWeek editedFollows = checkShape(checks, type, start, end, follows);
    checks.validated();
    boolean editedActive = newActive.orElse(active());
    if (start.equals(startDate)
        && end.equals(endDate)
        && editedDescription.equals(description)
        && editedFollows == followsWeekday
        && editedActive == active()) {
      return this;
    }
    return new CalendarEvent(
        id,
        type,
        start,
        end,
        editedDescription,
        editedFollows,
        audit.edited(editedActive, by, now));
  }

  public static LocalDate earliestStartOverlapping(LocalDate date) {
    return LocalDate.of(date.getYear() - 1, 1, 1);
  }

  public boolean covers(LocalDate date) {
    return !date.isBefore(startDate) && !date.isAfter(endDate);
  }

  public boolean overlaps(LocalDate from, LocalDate to) {
    return !startDate.isAfter(to) && !from.isAfter(endDate);
  }

  public boolean removesLessons() {
    return type != CalendarEventType.SCHOOL_SATURDAY;
  }

  public void requireCompatibleWith(Collection<CalendarEvent> others) {
    if (!active()) {
      return;
    }
    for (CalendarEvent other : others) {
      if (other.id.equals(id) || !other.active() || !other.overlaps(startDate, endDate)) {
        continue;
      }
      if (type == CalendarEventType.SCHOOL_SATURDAY
          || other.type == CalendarEventType.SCHOOL_SATURDAY) {
        throw new DomainException(
            ProblemCode.ACADEMIC_TERM_CONFLICT,
            "A school Saturday shares a date with the event " + other.id);
      }
    }
  }

  public boolean active() {
    return audit.active();
  }

  private static void checkYear(FieldChecks checks, String field, LocalDate date) {
    if (date != null && (date.getYear() < MIN_YEAR || date.getYear() > MAX_YEAR)) {
      checks.add(
          field, FieldErrorCode.INVALID_VALUE, field + " must be in the years 2000 to 2100 (R-01)");
    }
  }

  private static DayOfWeek checkShape(
      FieldChecks checks,
      CalendarEventType type,
      LocalDate start,
      LocalDate end,
      String followsWeekday) {
    checkYear(checks, "start_date", start);
    checkYear(checks, "end_date", end);
    if (start != null && end != null && end.isBefore(start)) {
      checks.add("end_date", FieldErrorCode.START_NOT_BEFORE_END, "The end comes before the start");
    } else if (start != null && end != null && end.getYear() > start.getYear() + 1) {
      checks.add(
          "end_date",
          FieldErrorCode.INVALID_VALUE,
          "An event ends at most in the next year (R-01)");
    }
    if (type != CalendarEventType.SCHOOL_SATURDAY) {
      if (followsWeekday != null) {
        checks.add(
            "follows_weekday",
            FieldErrorCode.INVALID_VALUE,
            "Only a school Saturday follows a weekday");
      }
      return null;
    }
    if (start != null && start.getDayOfWeek() != DayOfWeek.SATURDAY) {
      checks.add(
          "start_date",
          FieldErrorCode.SCHOOL_SATURDAY_NOT_SATURDAY,
          "A school Saturday falls on a Saturday");
    }
    if (start != null && end != null && !end.equals(start)) {
      checks.add("end_date", FieldErrorCode.INVALID_VALUE, "A school Saturday is a single day");
    }
    DayOfWeek follows = checks.choice("follows_weekday", followsWeekday, DayOfWeek.class);
    if (follows != null && !SCHOOL_DAYS.contains(follows)) {
      checks.add(
          "follows_weekday",
          FieldErrorCode.INVALID_VALUE,
          "It follows a weekday, Monday to Friday");
      return null;
    }
    return follows;
  }
}
