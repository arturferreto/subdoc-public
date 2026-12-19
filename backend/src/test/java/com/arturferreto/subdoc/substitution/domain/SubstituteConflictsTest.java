package com.arturferreto.subdoc.substitution.domain;

import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.FIRST;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.PHYSICS_1;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.SECOND;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.lesson;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CHEMISTRY_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.JOAO;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M1;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MARIA;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MATH_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.WEDNESDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.inStatus;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.pending;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.academic.domain.TeachingSchedule;
import com.arturferreto.subdoc.academic.domain.TimeSlot;
import com.arturferreto.subdoc.academic.domain.TimeSlotId;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.UserId;
import java.util.List;
import org.junit.jupiter.api.Test;

class SubstituteConflictsTest {

  private static final Teacher MARIA_TEACHER =
      new Teacher(MARIA.id(), MARIA.name(), Role.TEACHER, true, 1);

  private final ConflictDetector detector = new ConflictDetector();
  private final Substitution proposed = pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, M1);

  private static ScheduleLock mariaLockWith(Substitution... others) {
    ScheduleLock lock = ScheduleLock.forTeacher(MARIA.id(), WEDNESDAY);
    for (Substitution other : others) {
      lock = lock.holding(other);
    }
    return lock;
  }

  @Test
  void aFreeSubstituteHasNoConflict() {
    assertThat(detector.substitute(proposed, MARIA.id(), mariaLockWith(), List.of())).isEmpty();
  }

  @Test
  void rule1TheRequesterIsNotTheSubstitute() {
    assertThat(
            detector.substitute(
                proposed, JOAO.id(), ScheduleLock.forTeacher(JOAO.id(), WEDNESDAY), List.of()))
        .extracting(Conflict::code)
        .containsExactly(ConflictCode.REQUESTER_IS_SUBSTITUTE);
  }

  @Test
  void rule3TheSubstituteIsInAnotherSubstitutionAtThatTime() {
    Substitution covering =
        inStatus(
            pending("s0", new Person(new UserId("ana"), "Ana"), MATH_2, WEDNESDAY, M1),
            SubstitutionStatus.WAITING_CONFIRMATION,
            MARIA);
    Substitution absent = pending("s9", MARIA, MATH_2, WEDNESDAY, M2);
    Substitution twoSlots = pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, M1, M2);

    assertThat(
            detector.substitute(twoSlots, MARIA.id(), mariaLockWith(covering, absent), List.of()))
        .extracting(Conflict::code, Conflict::timeSlotId, Conflict::conflictingSubstitutionId)
        .containsExactly(
            tuple(ConflictCode.SUBSTITUTE_SCHEDULE_CONFLICT, M1.timeSlotId(), covering.id()),
            tuple(ConflictCode.SUBSTITUTE_SCHEDULE_CONFLICT, M2.timeSlotId(), absent.id()));
  }

  @Test
  void rule4TheSubstituteHasARegularLessonAtThatTime() {
    TeachingSchedule physics = lesson("l2", MARIA_TEACHER, PHYSICS_1, SECOND, "WEDNESDAY");
    TeachingSchedule before = lesson("l1", MARIA_TEACHER, PHYSICS_1, FIRST, "WEDNESDAY");

    List<Conflict> found =
        detector.substitute(proposed, MARIA.id(), mariaLockWith(), List.of(before, physics));

    assertThat(found)
        .extracting(
            Conflict::code,
            Conflict::teacherId,
            Conflict::classId,
            Conflict::offeringId,
            Conflict::conflictingSubstitutionId)
        .containsExactly(
            tuple(
                ConflictCode.SUBSTITUTE_REGULAR_CLASS_CONFLICT,
                MARIA.id(),
                PHYSICS_1.classId(),
                PHYSICS_1.id(),
                null));
    assertThat(found.getFirst().range()).isEqualTo(SECOND.range());
  }

  @Test
  void theRulesComeInTheirOrderAndTheOwnEntriesAreIgnored() {
    TeachingSchedule physics = lesson("l2", MARIA_TEACHER, PHYSICS_1, SECOND, "WEDNESDAY");
    Substitution absent = pending("s9", MARIA, MATH_2, WEDNESDAY, M1);
    Substitution withMaria = inStatus(proposed, SubstitutionStatus.WAITING_CONFIRMATION, MARIA);

    assertThat(detector.substitute(proposed, MARIA.id(), mariaLockWith(absent), List.of(physics)))
        .extracting(Conflict::code)
        .containsExactly(
            ConflictCode.SUBSTITUTE_SCHEDULE_CONFLICT,
            ConflictCode.SUBSTITUTE_REGULAR_CLASS_CONFLICT);
    assertThat(detector.substitute(withMaria, MARIA.id(), mariaLockWith(withMaria), List.of()))
        .isEmpty();
  }

  @Test
  void aPartialOverlapWithALessonConflicts() {
    TeachingSchedule halfway =
        lesson(
            "l3",
            MARIA_TEACHER,
            PHYSICS_1,
            TimeSlot.create(
                new TimeSlotId("x"),
                "Meio",
                "MORNING",
                "09:00",
                "09:40",
                9,
                new UserId("adm"),
                SubstitutionFixtures.NOW),
            "WEDNESDAY");

    assertThat(detector.substitute(proposed, MARIA.id(), mariaLockWith(), List.of(halfway)))
        .extracting(Conflict::code)
        .containsExactly(ConflictCode.SUBSTITUTE_REGULAR_CLASS_CONFLICT);
  }

  @Test
  void theSubstituteHoldsAnEntryForEachTimeSlotConfirmedOnlyAfterTheAcceptance() {
    Substitution twoSlots = pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, M1, M2);
    Substitution waiting = inStatus(twoSlots, SubstitutionStatus.WAITING_CONFIRMATION, MARIA);
    Substitution confirmed = inStatus(twoSlots, SubstitutionStatus.CONFIRMED, MARIA);

    assertThat(waiting.lockEntries())
        .filteredOn(entry -> entry.role() == LockRole.SUBSTITUTE)
        .extracting(LockEntry::teacherId, LockEntry::timeSlotId, LockEntry::confirmed)
        .containsExactly(
            tuple(MARIA.id(), M1.timeSlotId(), false), tuple(MARIA.id(), M2.timeSlotId(), false));
    assertThat(confirmed.lockEntries()).allMatch(LockEntry::confirmed);
    assertThat(waiting.lockIds()).contains("teacher_maria_2026-10-14");
    assertThat(mariaLockWith(waiting).entries()).hasSize(2);
  }

  @Test
  void anAdminSubstitutesOnlyWithALessonInEffectOnTheDate() {
    Teacher admin = new Teacher(MARIA.id(), MARIA.name(), Role.ADMIN, true, 1);
    TeachingSchedule monday = lesson("l9", admin, PHYSICS_1, FIRST, "MONDAY");
    TeachingSchedule ended =
        lesson("l8", admin, PHYSICS_1, FIRST, "MONDAY", "2026-01-01", "2026-06-30");

    assertThat(SubstituteEligibility.canSubstitute(admin, List.of(monday), WEDNESDAY)).isTrue();
    assertThat(SubstituteEligibility.canSubstitute(admin, List.of(ended), WEDNESDAY)).isFalse();
    assertThat(SubstituteEligibility.canSubstitute(admin, List.of(), WEDNESDAY)).isFalse();
    assertThat(SubstituteEligibility.canSubstitute(MARIA_TEACHER, List.of(), WEDNESDAY)).isTrue();
    assertThat(
            SubstituteEligibility.canSubstitute(
                new Teacher(MARIA.id(), MARIA.name(), Role.TEACHER, false, 1),
                List.of(),
                WEDNESDAY))
        .isFalse();
  }
}
