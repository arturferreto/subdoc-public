package com.arturferreto.subdoc.academic.domain;

import static com.arturferreto.subdoc.academic.domain.CourseTest.ADMIN;
import static com.arturferreto.subdoc.academic.domain.CourseTest.NOW;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.AFTERNOON_FIRST;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.ANA;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.FIRST;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.FOURTH;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.MATH_1;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.PHYSICS_1;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.SECOND;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.THIRD;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.lesson;
import static org.assertj.core.api.Assertions.assertThat;

import com.arturferreto.subdoc.shared.domain.Patch;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class EffectiveScheduleServiceTest {

  private static final LocalDate MONDAY = LocalDate.parse("2026-10-19");

  private static final LocalDate SATURDAY = LocalDate.parse("2026-10-24");

  private static final List<TimeSlot> SLOTS =
      List.of(FIRST, SECOND, THIRD, FOURTH, AFTERNOON_FIRST);

  private final EffectiveScheduleService service = new EffectiveScheduleService();
  private final TeachingSchedule physicsFirst = lesson("l1", ANA, PHYSICS_1, FIRST, "MONDAY");
  private final TeachingSchedule physicsSecond = lesson("l2", ANA, PHYSICS_1, SECOND, "MONDAY");
  private final TeachingSchedule mathThird = lesson("l3", ANA, MATH_1, THIRD, "MONDAY");
  private final TeachingSchedule tuesday = lesson("l4", ANA, MATH_1, FIRST, "TUESDAY");
  private final List<TeachingSchedule> lessons =
      List.of(mathThird, tuesday, physicsSecond, physicsFirst);

  @Test
  void anOrdinaryDayHasTheLessonsOfItsWeekdayByStartTime() {
    assertThat(service.dayOf(MONDAY, lessons, List.of()).lessons())
        .containsExactly(physicsFirst, physicsSecond, mathThird);
  }

  @Test
  void aHolidayOrRecessRemovesEveryLesson() {
    CalendarEvent holiday = event("e1", "HOLIDAY", "2026-10-19", "2026-10-19", null);
    CalendarEvent recess = event("e2", "RECESS", "2026-10-12", "2026-10-23", null);

    assertThat(service.dayOf(MONDAY, lessons, List.of(holiday)).lessons()).isEmpty();
    assertThat(service.dayOf(MONDAY, lessons, List.of(recess)).lessons()).isEmpty();
  }

  @Test
  void aSchoolDayIsAWeekdayWithoutHolidayOrASchoolSaturday() {
    CalendarEvent holiday = event("e1", "HOLIDAY", "2026-10-19", "2026-10-19", null);
    CalendarEvent schoolSaturday =
        event("e2", "SCHOOL_SATURDAY", "2026-10-24", "2026-10-24", "MONDAY");

    assertThat(service.isSchoolDay(MONDAY, List.of())).isTrue();
    assertThat(service.isSchoolDay(MONDAY, List.of(holiday))).isFalse();
    assertThat(service.isSchoolDay(SATURDAY, List.of())).isFalse();
    assertThat(service.isSchoolDay(SATURDAY, List.of(schoolSaturday))).isTrue();
    assertThat(service.isSchoolDay(SATURDAY.plusDays(1), List.of())).isFalse();
  }

  @Test
  void anInactiveHolidayDoesNotCount() {
    CalendarEvent holiday =
        event("e1", "HOLIDAY", "2026-10-19", "2026-10-19", null)
            .edit(
                Patch.absent(),
                Patch.absent(),
                Patch.absent(),
                Patch.absent(),
                Patch.of(false),
                ADMIN,
                NOW);

    assertThat(service.dayOf(MONDAY, lessons, List.of(holiday)).lessons()).hasSize(3);
  }

  @Test
  void aSchoolSaturdayHasTheLessonsOfTheWeekdayItFollows() {
    CalendarEvent saturday = event("e3", "SCHOOL_SATURDAY", "2026-10-24", "2026-10-24", "TUESDAY");

    assertThat(service.dayOf(SATURDAY, lessons, List.of(saturday)).lessons())
        .containsExactly(tuesday);
    assertThat(service.dayOf(SATURDAY, lessons, List.of()).lessons()).isEmpty();
  }

  @Test
  void theValidityPeriodAndTheActiveFlagApply() {
    TeachingSchedule ended = lesson("l5", ANA, MATH_1, FIRST, "MONDAY", null, "2026-10-18");
    TeachingSchedule future = lesson("l6", ANA, MATH_1, SECOND, "MONDAY", "2026-10-20", null);
    TeachingSchedule inactive =
        lesson("l7", ANA, MATH_1, THIRD, "MONDAY")
            .edit(Patch.absent(), Patch.absent(), Patch.of(false), ADMIN, NOW);

    assertThat(service.dayOf(MONDAY, List.of(ended, future, inactive), List.of()).lessons())
        .isEmpty();
  }

  @Test
  void adjacentLessonsOfTheSameOfferingAreOneOccurrence() {
    List<List<TeachingSchedule>> occurrences =
        service.occurrences(service.dayOf(MONDAY, lessons, List.of()), SLOTS);

    assertThat(occurrences)
        .containsExactly(List.of(physicsFirst, physicsSecond), List.of(mathThird));
  }

  @Test
  void anotherOfferingInBetweenSplitsTheOccurrences() {
    TeachingSchedule physicsThird = lesson("l8", ANA, PHYSICS_1, THIRD, "MONDAY");
    TeachingSchedule mathSecond = lesson("l9", ANA, MATH_1, SECOND, "MONDAY");

    assertThat(
            service.occurrences(
                service.dayOf(MONDAY, List.of(physicsFirst, mathSecond, physicsThird), List.of()),
                SLOTS))
        .hasSize(3);
  }

  @Test
  void aFreePeriodInBetweenSplitsTheOccurrences() {
    TeachingSchedule physicsThird = lesson("l8", ANA, PHYSICS_1, THIRD, "MONDAY");

    assertThat(
            service.occurrences(
                service.dayOf(MONDAY, List.of(physicsFirst, physicsThird), List.of()), SLOTS))
        .containsExactly(List.of(physicsFirst), List.of(physicsThird));
  }

  @Test
  void theBreakBetweenTwoPeriodsDoesNotSplitThem() {
    TeachingSchedule physicsThird = lesson("l8", ANA, PHYSICS_1, THIRD, "MONDAY");
    TeachingSchedule physicsFourth = lesson("l9", ANA, PHYSICS_1, FOURTH, "MONDAY");

    assertThat(
            service.occurrences(
                service.dayOf(MONDAY, List.of(physicsThird, physicsFourth), List.of()), SLOTS))
        .containsExactly(List.of(physicsThird, physicsFourth));
  }

  @Test
  void anotherShiftSplitsTheOccurrences() {
    TeachingSchedule physicsAfternoon = lesson("l8", ANA, PHYSICS_1, AFTERNOON_FIRST, "MONDAY");
    TeachingSchedule physicsFifth = lesson("l9", ANA, PHYSICS_1, FOURTH, "MONDAY");

    assertThat(
            service.occurrences(
                service.dayOf(MONDAY, List.of(physicsFifth, physicsAfternoon), List.of()), SLOTS))
        .hasSize(2);
  }

  @Test
  void anInactiveTimeSlotInBetweenDoesNotSplit() {
    TeachingSchedule physicsThird = lesson("l8", ANA, PHYSICS_1, THIRD, "MONDAY");
    List<TimeSlot> withoutSecond =
        List.of(FIRST, SECOND.deactivate(ADMIN, NOW), THIRD, FOURTH, AFTERNOON_FIRST);

    assertThat(
            service.occurrences(
                service.dayOf(MONDAY, List.of(physicsFirst, physicsThird), List.of()),
                withoutSecond))
        .containsExactly(List.of(physicsFirst, physicsThird));
  }

  private static CalendarEvent event(
      String id, String type, String start, String end, String followsWeekday) {
    return CalendarEvent.create(
        new CalendarEventId(id), type, start, end, "Evento", followsWeekday, ADMIN, NOW);
  }
}
