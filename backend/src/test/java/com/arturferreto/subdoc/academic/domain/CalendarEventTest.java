package com.arturferreto.subdoc.academic.domain;

import static com.arturferreto.subdoc.academic.domain.CourseTest.ADMIN;
import static com.arturferreto.subdoc.academic.domain.CourseTest.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.shared.domain.Patch;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class CalendarEventTest {

  private final CalendarEvent saturday =
      event("e1", "SCHOOL_SATURDAY", "2026-10-24", "2026-10-24", "MONDAY");

  @Test
  void aSchoolSaturdayFollowsAWeekday() {
    assertThat(saturday.followsWeekday()).isEqualTo(DayOfWeek.MONDAY);
    assertThat(saturday.removesLessons()).isFalse();
    assertThat(saturday.covers(LocalDate.parse("2026-10-24"))).isTrue();
  }

  @Test
  void aSchoolSaturdayIsOneSaturdayFollowingMondayToFriday() {
    assertFields(
        () -> event("e1", "SCHOOL_SATURDAY", "2026-10-23", "2026-10-23", "MONDAY"),
        tuple("start_date", FieldErrorCode.SCHOOL_SATURDAY_NOT_SATURDAY));
    assertFields(
        () -> event("e1", "SCHOOL_SATURDAY", "2026-10-24", "2026-10-31", "MONDAY"),
        tuple("end_date", FieldErrorCode.INVALID_VALUE));
    assertFields(
        () -> event("e1", "SCHOOL_SATURDAY", "2026-10-24", "2026-10-24", null),
        tuple("follows_weekday", FieldErrorCode.REQUIRED));
    assertFields(
        () -> event("e1", "SCHOOL_SATURDAY", "2026-10-24", "2026-10-24", "SUNDAY"),
        tuple("follows_weekday", FieldErrorCode.INVALID_VALUE));
  }

  @Test
  void holidaysAndRecessesAreRangesWithoutAWeekday() {
    CalendarEvent recess = event("e2", "RECESS", "2026-07-13", "2026-07-24", null);

    assertThat(recess.removesLessons()).isTrue();
    assertThat(recess.covers(LocalDate.parse("2026-07-24"))).isTrue();
    assertThat(recess.covers(LocalDate.parse("2026-07-25"))).isFalse();
    assertFields(
        () -> event("e3", "HOLIDAY", "2026-11-02", "2026-11-02", "MONDAY"),
        tuple("follows_weekday", FieldErrorCode.INVALID_VALUE));
    assertFields(
        () -> event("e3", "RECESS", "2026-07-24", "2026-07-13", null),
        tuple("end_date", FieldErrorCode.START_NOT_BEFORE_END));
    assertFields(
        () ->
            CalendarEvent.create(
                new CalendarEventId("e4"),
                "FEAST",
                "2026-11-02",
                "2026-11-02",
                "",
                null,
                ADMIN,
                NOW),
        tuple("type", FieldErrorCode.INVALID_VALUE),
        tuple("description", FieldErrorCode.REQUIRED));
  }

  @Test
  void theDatesAreInTheYears2000To2100AndAnEventEndsAtMostTheNextYear() {
    assertFields(
        () -> event("e2", "RECESS", "2026-07-13", "2062-07-24", null),
        tuple("end_date", FieldErrorCode.INVALID_VALUE));
    assertFields(
        () -> event("e2", "HOLIDAY", "1999-12-31", "1999-12-31", null),
        tuple("start_date", FieldErrorCode.INVALID_VALUE),
        tuple("end_date", FieldErrorCode.INVALID_VALUE));
    assertFields(
        () -> event("e2", "HOLIDAY", "2101-01-01", "2101-01-01", null),
        tuple("start_date", FieldErrorCode.INVALID_VALUE),
        tuple("end_date", FieldErrorCode.INVALID_VALUE));
    assertFields(
        () -> event("e2", "RECESS", "+10000-01-01", "+10000-01-02", null),
        tuple("start_date", FieldErrorCode.INVALID_VALUE),
        tuple("end_date", FieldErrorCode.INVALID_VALUE));
    assertThat(event("e2", "RECESS", "2026-12-21", "2027-02-26", null).endDate())
        .isEqualTo("2027-02-26");
    assertThat(CalendarEvent.earliestStartOverlapping(LocalDate.parse("2027-02-01")))
        .isEqualTo("2026-01-01");
  }

  @Test
  void aSchoolSaturdayCannotFallOnAHolidayOrRecessOrAnotherSchoolSaturday() {
    CalendarEvent recess = event("e2", "RECESS", "2026-10-19", "2026-10-30", null);
    CalendarEvent other = event("e3", "SCHOOL_SATURDAY", "2026-10-24", "2026-10-24", "FRIDAY");

    assertCode(
        () -> saturday.requireCompatibleWith(List.of(recess)), ProblemCode.ACADEMIC_TERM_CONFLICT);
    assertCode(
        () -> recess.requireCompatibleWith(List.of(saturday)), ProblemCode.ACADEMIC_TERM_CONFLICT);
    assertCode(
        () -> saturday.requireCompatibleWith(List.of(other)), ProblemCode.ACADEMIC_TERM_CONFLICT);
  }

  @Test
  void holidaysMayOverlapRecessesAndInactiveEventsDoNotCount() {
    CalendarEvent recess = event("e2", "RECESS", "2026-12-21", "2027-01-29", null);
    CalendarEvent christmas = event("e3", "HOLIDAY", "2026-12-25", "2026-12-25", null);
    CalendarEvent inactiveRecess =
        event("e4", "RECESS", "2026-10-19", "2026-10-30", null)
            .edit(
                Patch.absent(),
                Patch.absent(),
                Patch.absent(),
                Patch.absent(),
                Patch.of(false),
                ADMIN,
                NOW);

    christmas.requireCompatibleWith(List.of(recess));
    saturday.requireCompatibleWith(List.of(inactiveRecess, saturday));
  }

  @Test
  void anEditKeepsTheTypeAndChecksTheShapeAgain() {
    CalendarEvent moved =
        saturday.edit(
            Patch.of("2026-10-31"),
            Patch.of("2026-10-31"),
            Patch.absent(),
            Patch.of("FRIDAY"),
            Patch.absent(),
            ADMIN,
            NOW);

    assertThat(moved.startDate()).isEqualTo("2026-10-31");
    assertThat(moved.followsWeekday()).isEqualTo(DayOfWeek.FRIDAY);
    assertThat(moved.audit().version()).isEqualTo(2);
    assertFields(
        () ->
            saturday.edit(
                Patch.of("2026-10-30"),
                Patch.of("2026-10-30"),
                Patch.absent(),
                Patch.absent(),
                Patch.absent(),
                ADMIN,
                NOW),
        tuple("start_date", FieldErrorCode.SCHOOL_SATURDAY_NOT_SATURDAY));
    assertFields(
        () ->
            saturday.edit(
                Patch.absent(),
                Patch.absent(),
                Patch.absent(),
                Patch.of(null),
                Patch.absent(),
                ADMIN,
                NOW),
        tuple("follows_weekday", FieldErrorCode.REQUIRED));
    assertThat(
            saturday.edit(
                Patch.absent(),
                Patch.absent(),
                Patch.of("Reposição"),
                Patch.of("MONDAY"),
                Patch.absent(),
                ADMIN,
                NOW))
        .isSameAs(saturday);
  }

  private static CalendarEvent event(
      String id, String type, String start, String end, String followsWeekday) {
    return CalendarEvent.create(
        new CalendarEventId(id), type, start, end, "Reposição", followsWeekday, ADMIN, NOW);
  }

  private static void assertCode(ThrowingCallable call, ProblemCode code) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(DomainException.class, ex -> assertThat(ex.code()).isEqualTo(code));
  }

  private static void assertFields(
      ThrowingCallable call, org.assertj.core.groups.Tuple... expected) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(
            DomainException.class,
            ex ->
                assertThat(ex.violations())
                    .extracting(FieldViolation::field, FieldViolation::code)
                    .containsExactly(expected));
  }
}
