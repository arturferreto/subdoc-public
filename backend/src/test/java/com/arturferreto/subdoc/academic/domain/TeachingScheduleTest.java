package com.arturferreto.subdoc.academic.domain;

import static com.arturferreto.subdoc.academic.domain.CourseTest.ADMIN;
import static com.arturferreto.subdoc.academic.domain.CourseTest.NOW;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.ANA;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.BIA;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.EARLY_LONG;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.FIRST;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.PHYSICS_1;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.SECOND;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.lesson;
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
import org.junit.jupiter.api.Test;

class TeachingScheduleTest {

  @Test
  void aLessonCopiesTheOfferingAndTheTimesOfItsTimeSlot() {
    TeachingSchedule lesson = lesson("l1", ANA, PHYSICS_1, FIRST, "MONDAY");

    assertThat(lesson.weekday()).isEqualTo(DayOfWeek.MONDAY);
    assertThat(lesson.classId()).isEqualTo(PHYSICS_1.classId());
    assertThat(lesson.courseId()).isEqualTo(PHYSICS_1.courseId());
    assertThat(lesson.subjectId()).isEqualTo(PHYSICS_1.subjectId());
    assertThat(lesson.range()).isEqualTo(FIRST.range());
    assertThat(lesson.validFrom()).isNull();
  }

  @Test
  void theValidityEndsOnOrAfterItsStart() {
    assertThatThrownBy(
            () -> lesson("l1", ANA, PHYSICS_1, FIRST, "FUNDAY", "2026-08-01", "2026-07-01"))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex ->
                assertThat(ex.violations())
                    .extracting(FieldViolation::field, FieldViolation::code)
                    .containsExactly(
                        tuple("weekday", FieldErrorCode.INVALID_VALUE),
                        tuple("valid_until", FieldErrorCode.START_NOT_BEFORE_END)));
    TeachingSchedule oneDay =
        lesson("l1", ANA, PHYSICS_1, FIRST, "MONDAY", "2026-08-03", "2026-08-03");
    assertThat(oneDay.validOn(LocalDate.parse("2026-08-03"))).isTrue();
    assertThat(oneDay.validOn(LocalDate.parse("2026-08-04"))).isFalse();
  }

  @Test
  void lessonsAreOnlyFromMondayToFriday() {
    for (String weekend : new String[] {"SATURDAY", "SUNDAY"}) {
      assertThatThrownBy(() -> lesson("l1", ANA, PHYSICS_1, FIRST, weekend))
          .isInstanceOfSatisfying(
              DomainException.class,
              ex ->
                  assertThat(ex.violations())
                      .extracting(FieldViolation::field, FieldViolation::code)
                      .containsExactly(tuple("weekday", FieldErrorCode.INVALID_VALUE)));
    }
    assertThat(lesson("l1", ANA, PHYSICS_1, FIRST, "FRIDAY").weekday()).isEqualTo(DayOfWeek.FRIDAY);
  }

  @Test
  void theReferencesAreActive() {
    Teacher inactive = new Teacher(ANA.id(), false);
    assertThatThrownBy(() -> lesson("l1", inactive, PHYSICS_1, FIRST, "MONDAY"))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> assertThat(ex.code()).isEqualTo(ProblemCode.INACTIVE_REFERENCE));
    TimeSlot inactiveSlot = FIRST.deactivate(ADMIN, NOW);
    assertThatThrownBy(() -> lesson("l1", ANA, PHYSICS_1, inactiveSlot, "MONDAY"))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> assertThat(ex.code()).isEqualTo(ProblemCode.INACTIVE_REFERENCE));
  }

  @Test
  void anEditChangesTheValidityOrTheActiveFlag() {
    TeachingSchedule lesson = lesson("l1", ANA, PHYSICS_1, FIRST, "MONDAY");

    TeachingSchedule bounded =
        lesson.edit(Patch.of("2026-08-01"), Patch.absent(), Patch.absent(), ADMIN, NOW);
    TeachingSchedule open =
        bounded.edit(Patch.of(null), Patch.absent(), Patch.absent(), ADMIN, NOW);

    assertThat(bounded.validFrom()).isEqualTo("2026-08-01");
    assertThat(bounded.audit().version()).isEqualTo(2);
    assertThat(open.validFrom()).isNull();
    assertThat(lesson.edit(Patch.of(null), Patch.of(null), Patch.of(true), ADMIN, NOW))
        .isSameAs(lesson);
  }

  @Test
  void lockEntriesOverlapByTimeAndValidity() {
    GridLock.Entry monday = lesson("l1", ANA, PHYSICS_1, FIRST, "MONDAY").lockEntry();
    GridLock.Entry partial = lesson("l2", BIA, PHYSICS_1, EARLY_LONG, "MONDAY").lockEntry();
    GridLock.Entry next = lesson("l3", BIA, PHYSICS_1, SECOND, "MONDAY").lockEntry();
    GridLock.Entry firstHalf =
        lesson("l4", ANA, PHYSICS_1, FIRST, "MONDAY", null, "2026-06-30").lockEntry();
    GridLock.Entry secondHalf =
        lesson("l5", ANA, PHYSICS_1, FIRST, "MONDAY", "2026-07-01", null).lockEntry();
    GridLock.Entry august =
        lesson("l6", ANA, PHYSICS_1, FIRST, "MONDAY", "2026-08-01", "2026-08-31").lockEntry();

    assertThat(monday.overlaps(partial)).isTrue();
    assertThat(monday.overlaps(next)).isFalse();
    assertThat(firstHalf.overlaps(secondHalf)).isFalse();
    assertThat(monday.overlaps(firstHalf)).isTrue();
    assertThat(secondHalf.overlaps(august)).isTrue();
    assertThat(firstHalf.overlaps(august)).isFalse();
  }

  @Test
  void aLockKeepsOneEntryPerLesson() {
    TeachingSchedule lesson = lesson("l1", ANA, PHYSICS_1, FIRST, "MONDAY");
    GridLock lock = GridLock.empty(GridLock.teacherLockId(ANA.id(), DayOfWeek.MONDAY));

    GridLock twice = lock.with(lesson.lockEntry()).with(lesson.lockEntry());

    assertThat(twice.id()).isEqualTo("teacher_ana_MONDAY");
    assertThat(twice.entries()).hasSize(1);
    assertThat(twice.overlapping(lesson.lockEntry())).isEmpty();
    assertThat(twice.without(lesson.id()).entries()).isEmpty();
    assertThat(GridLock.classLockId(PHYSICS_1.classId(), DayOfWeek.FRIDAY))
        .isEqualTo("class_k1_FRIDAY");
  }
}
