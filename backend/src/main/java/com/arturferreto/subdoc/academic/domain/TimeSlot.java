package com.arturferreto.subdoc.academic.domain;

import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.Patch;
import java.time.Instant;
import java.time.LocalTime;
import java.util.Objects;

public record TimeSlot(
    TimeSlotId id,
    String name,
    Shift shift,
    LocalTimeRange range,
    int order,
    RecordAudit audit,
    boolean inTimetable) {

  static final int NAME_MAX_LENGTH = 60;

  public TimeSlot {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(shift, "shift");
    Objects.requireNonNull(range, "range");
    Objects.requireNonNull(audit, "audit");
  }

  public static TimeSlot create(
      TimeSlotId id,
      String name,
      String shift,
      String startTime,
      String endTime,
      Integer order,
      UserId by,
      Instant now) {
    FieldChecks checks = new FieldChecks();
    String checkedName = checks.text("name", name, NAME_MAX_LENGTH);
    Shift checkedShift = checks.choice("shift", shift, Shift.class);
    LocalTimeRange range =
        range(checks, checks.time("start_time", startTime), checks.time("end_time", endTime));
    Integer checkedOrder = checks.between("order", order, 1, Integer.MAX_VALUE);
    checks.validated();
    return new TimeSlot(
        id, checkedName, checkedShift, range, checkedOrder, RecordAudit.created(by, now), false);
  }

  public TimeSlot edit(
      Patch<String> newName,
      Patch<String> newShift,
      Patch<String> newStartTime,
      Patch<String> newEndTime,
      Patch<Integer> newOrder,
      Patch<Boolean> newActive,
      UserId by,
      Instant now) {
    FieldChecks checks = new FieldChecks();
    String editedName =
        newName.present() ? checks.text("name", newName.value(), NAME_MAX_LENGTH) : name;
    Shift editedShift =
        newShift.present() ? checks.choice("shift", newShift.value(), Shift.class) : shift;
    LocalTime start =
        newStartTime.present() ? checks.time("start_time", newStartTime.value()) : range.start();
    LocalTime end =
        newEndTime.present() ? checks.time("end_time", newEndTime.value()) : range.end();
    LocalTimeRange editedRange = range(checks, start, end);
    Integer editedOrder =
        newOrder.present()
            ? checks.between("order", newOrder.value(), 1, Integer.MAX_VALUE)
            : Integer.valueOf(order);
    checks.validated();
    boolean editedActive = newActive.orElse(active());
    if (editedName.equals(name)
        && editedShift == shift
        && editedRange.equals(range)
        && editedOrder == order
        && editedActive == active()) {
      return this;
    }
    return new TimeSlot(
        id,
        editedName,
        editedShift,
        editedRange,
        editedOrder,
        audit.edited(editedActive, by, now),
        inTimetable);
  }

  public TimeSlot newVersion(TimeSlotId newId, UserId by, Instant now) {
    return new TimeSlot(
        newId, name, shift, range, order, new RecordAudit(active(), now, by, now, by, 1), false);
  }

  public TimeSlot deactivate(UserId by, Instant now) {
    return active()
        ? new TimeSlot(id, name, shift, range, order, audit.edited(false, by, now), inTimetable)
        : this;
  }

  public TimeSlot markedInTimetable() {
    return new TimeSlot(id, name, shift, range, order, audit, true);
  }

  public boolean active() {
    return audit.active();
  }

  public UniqueKey uniqueKey() {
    return UniqueKey.timeSlot(shift, range);
  }

  public static UniqueKey key(String shift, String startTime, String endTime) {
    FieldChecks checks = new FieldChecks();
    Shift checkedShift = checks.choice("shift", shift, Shift.class);
    LocalTimeRange range =
        range(checks, checks.time("start_time", startTime), checks.time("end_time", endTime));
    checks.validated();
    return UniqueKey.timeSlot(checkedShift, range);
  }

  private static LocalTimeRange range(FieldChecks checks, LocalTime start, LocalTime end) {
    if (start == null || end == null) {
      return null;
    }
    if (!start.isBefore(end)) {
      checks.add(
          "end_time", FieldErrorCode.START_NOT_BEFORE_END, "The start must come before the end");
      return null;
    }
    return new LocalTimeRange(start, end);
  }
}
