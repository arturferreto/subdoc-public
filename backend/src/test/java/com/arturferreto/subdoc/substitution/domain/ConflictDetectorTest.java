package com.arturferreto.subdoc.substitution.domain;

import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CHEMISTRY_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.JOAO;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M1;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MARIA;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MATH_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.WEDNESDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.pending;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.slot;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import com.arturferreto.subdoc.academic.domain.ClassId;
import java.util.List;
import org.junit.jupiter.api.Test;

class ConflictDetectorTest {

  private final ConflictDetector detector = new ConflictDetector();

  private static Locks locksWith(Substitution proposed, Substitution... existing) {
    ScheduleLock requester = ScheduleLock.forTeacher(proposed.requester().id(), proposed.date());
    ScheduleLock schoolClass = ScheduleLock.forClass(proposed.lesson().classId(), proposed.date());
    for (Substitution other : existing) {
      requester = requester.holding(other);
      schoolClass = schoolClass.holding(other);
    }
    return new Locks(requester, schoolClass);
  }

  private record Locks(ScheduleLock requester, ScheduleLock schoolClass) {}

  private List<Conflict> conflicts(Substitution proposed, Substitution... existing) {
    Locks locks = locksWith(proposed, existing);
    return detector.requesterAndClass(proposed, locks.requester(), locks.schoolClass());
  }

  @Test
  void freeLocksHaveNoConflict() {
    assertThat(conflicts(pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, M1))).isEmpty();
  }

  @Test
  void rule6TheSameRequesterInTheSameClassAndTimeIsADuplicate() {
    Substitution existing = pending("s0", JOAO, CHEMISTRY_2, WEDNESDAY, M1, M2);

    assertThat(conflicts(pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, M2), existing))
        .extracting(Conflict::code, Conflict::timeSlotId, Conflict::conflictingSubstitutionId)
        .containsExactly(
            tuple(ConflictCode.DUPLICATE_SUBSTITUTION, M2.timeSlotId(), existing.id()));
  }

  @Test
  void rule5AnotherTeacherInTheSameClassAndTime() {
    Substitution maria = pending("s0", MARIA, MATH_2, WEDNESDAY, M1);

    List<Conflict> found = conflicts(pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, M1), maria);

    assertThat(found)
        .extracting(Conflict::code, Conflict::side, Conflict::teacherId, Conflict::classId)
        .containsExactly(
            tuple(
                ConflictCode.CLASS_SCHEDULE_CONFLICT,
                ScheduleSide.MAIN,
                MARIA.id(),
                CHEMISTRY_2.classId()));
  }

  @Test
  void rule2TheRequesterIsAlreadyInAnotherSubstitution() {
    LessonRef otherClass =
        new LessonRef(
            CHEMISTRY_2.offeringId(),
            CHEMISTRY_2.courseId(),
            CHEMISTRY_2.courseName(),
            CHEMISTRY_2.courseAcronym(),
            new ClassId("c3"),
            "3º Ano",
            2026,
            null,
            CHEMISTRY_2.subjectId(),
            CHEMISTRY_2.subjectName());
    Substitution elsewhere =
        pending("s0", JOAO, otherClass, WEDNESDAY, slot("x", "Longo", "08:00", "08:30", 1));

    assertThat(conflicts(pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, M1), elsewhere))
        .extracting(Conflict::code, Conflict::teacherId, Conflict::classId)
        .containsExactly(
            tuple(ConflictCode.REQUESTER_SCHEDULE_CONFLICT, JOAO.id(), new ClassId("c3")));
  }

  @Test
  void aDuplicateIsReportedOnceAndBeforeTheOtherRules() {
    Substitution duplicate = pending("s0", JOAO, CHEMISTRY_2, WEDNESDAY, M1);
    Substitution maria = pending("s9", MARIA, MATH_2, WEDNESDAY, M1);

    assertThat(conflicts(pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, M1), maria, duplicate))
        .extracting(Conflict::code, Conflict::conflictingSubstitutionId)
        .containsExactly(
            tuple(ConflictCode.DUPLICATE_SUBSTITUTION, duplicate.id()),
            tuple(ConflictCode.CLASS_SCHEDULE_CONFLICT, maria.id()));
  }

  @Test
  void touchingRangesDoNotOverlapAndTheOwnEntriesAreIgnored() {
    Substitution before = pending("s0", MARIA, MATH_2, WEDNESDAY, M1);
    Substitution proposed = pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, M2);

    assertThat(conflicts(proposed, before)).isEmpty();
    assertThat(conflicts(proposed, proposed)).isEmpty();
  }

  @Test
  void aPartialOverlapConflicts() {
    Substitution maria =
        pending("s0", MARIA, MATH_2, WEDNESDAY, slot("y", "Meio", "09:00", "09:30", 9));

    assertThat(conflicts(pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, M1), maria))
        .extracting(Conflict::code)
        .containsExactly(ConflictCode.CLASS_SCHEDULE_CONFLICT);
  }

  @Test
  void aLockReplacesTheEntriesOfTheSameSubstitution() {
    Substitution first = pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, M1, M2);
    Substitution edited = pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, M1);

    ScheduleLock lock = ScheduleLock.forClass(CHEMISTRY_2.classId(), WEDNESDAY);
    lock = lock.holding(first).holding(edited);

    assertThat(lock.entries()).extracting(LockEntry::timeSlotId).containsExactly(M1.timeSlotId());
    assertThat(lock.releasing(edited.id()).entries()).isEmpty();
  }
}
