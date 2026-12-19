package com.arturferreto.subdoc.substitution.domain;

import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.FOURTH;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.PHYSICS_1;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.SECOND;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.lesson;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CHEMISTRY_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.FRIDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.JOAO;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M1;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M3;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MARIA;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MARIA_ON_FRIDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MATH_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.WEDNESDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.inStatus;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.pending;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.swap;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.academic.domain.TeachingSchedule;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.UserId;
import java.util.List;
import org.junit.jupiter.api.Test;

class SwapConflictsTest {

  private static final Person ANA = new Person(new UserId("ana"), "Ana Lima");
  private static final Teacher JOAO_TEACHER =
      new Teacher(JOAO.id(), JOAO.name(), Role.TEACHER, true, 1);

  private final ConflictDetector detector = new ConflictDetector();
  private final Substitution proposed = swap("s1", CHEMISTRY_2, WEDNESDAY, MARIA_ON_FRIDAY, M1);

  private List<Conflict> onFriday(List<TeachingSchedule> joaoLessons, Substitution... others) {
    ScheduleLock joao = ScheduleLock.forTeacher(JOAO.id(), FRIDAY);
    ScheduleLock schoolClass = ScheduleLock.forClass(CHEMISTRY_2.classId(), FRIDAY);
    for (Substitution other : others) {
      joao = joao.holding(other);
      schoolClass = schoolClass.holding(other);
    }
    return detector.swapSide(proposed, joao, schoolClass, joaoLessons);
  }

  @Test
  void aFreeSwapSideHasNoConflict() {
    assertThat(onFriday(List.of())).isEmpty();
  }

  @Test
  void rule5TheClassAlreadyHasAnotherSubstitutionAtTheSwapTime() {
    Substitution other = pending("s0", ANA, MATH_2, FRIDAY, M3);

    assertThat(onFriday(List.of(), other))
        .extracting(
            Conflict::code,
            Conflict::side,
            Conflict::date,
            Conflict::timeSlotId,
            Conflict::conflictingSubstitutionId)
        .containsExactly(
            tuple(
                ConflictCode.CLASS_SCHEDULE_CONFLICT,
                ScheduleSide.SWAP,
                FRIDAY,
                M3.timeSlotId(),
                other.id()));
  }

  @Test
  void rule6TheRequesterAlreadyHasARecordInTheClassAtTheSwapTime() {
    Substitution other = pending("s0", JOAO, CHEMISTRY_2, FRIDAY, M3);

    assertThat(onFriday(List.of(), other))
        .extracting(Conflict::code, Conflict::side)
        .containsExactly(tuple(ConflictCode.DUPLICATE_SUBSTITUTION, ScheduleSide.SWAP));
  }

  @Test
  void rule2TheRequesterIsInAnotherSubstitutionAtTheSwapTime() {
    LessonRef elsewhere =
        new LessonRef(
            PHYSICS_1.id(),
            CHEMISTRY_2.courseId(),
            CHEMISTRY_2.courseName(),
            CHEMISTRY_2.courseAcronym(),
            PHYSICS_1.classId(),
            "1º Ano",
            2026,
            null,
            PHYSICS_1.subjectId(),
            "Física");
    Substitution covering =
        inStatus(
            pending("s0", ANA, elsewhere, FRIDAY, M3),
            SubstitutionStatus.WAITING_CONFIRMATION,
            JOAO);

    assertThat(onFriday(List.of(), covering))
        .extracting(Conflict::code, Conflict::side, Conflict::teacherId)
        .containsExactly(
            tuple(ConflictCode.REQUESTER_SCHEDULE_CONFLICT, ScheduleSide.SWAP, JOAO.id()));
  }

  @Test
  void rule4TheRequesterHasARegularLessonAtTheSwapTime() {
    TeachingSchedule physics = lesson("l1", JOAO_TEACHER, PHYSICS_1, FOURTH, "FRIDAY");

    assertThat(onFriday(List.of(physics)))
        .extracting(
            Conflict::code,
            Conflict::side,
            Conflict::teacherId,
            Conflict::offeringId,
            Conflict::date)
        .containsExactly(
            tuple(
                ConflictCode.SUBSTITUTE_REGULAR_CLASS_CONFLICT,
                ScheduleSide.SWAP,
                JOAO.id(),
                PHYSICS_1.id(),
                FRIDAY));
  }

  @Test
  void onTheSameDayTheTwoSwappedLessonsDoNotConflict() {
    ClassSwap sameDay = new ClassSwap(MARIA, MATH_2, WEDNESDAY, List.of(M3));
    Substitution s = swap("s1", CHEMISTRY_2, WEDNESDAY, sameDay, M1);
    TeachingSchedule own = lesson("l0", JOAO_TEACHER, PHYSICS_1, SECOND, "WEDNESDAY");
    ScheduleLock joao = ScheduleLock.forTeacher(JOAO.id(), WEDNESDAY).holding(s);
    ScheduleLock schoolClass = ScheduleLock.forClass(CHEMISTRY_2.classId(), WEDNESDAY).holding(s);

    assertThat(detector.swapSide(s, joao, schoolClass, List.of(own))).isEmpty();
    assertThat(detector.requesterAndClass(s, joao, schoolClass)).isEmpty();
  }

  @Test
  void theAbsentRequesterStaysBusyAtTheOriginalTime() {
    Substitution other = pending("s2", ANA, MATH_2, WEDNESDAY, M1);
    ScheduleLock joao = ScheduleLock.forTeacher(JOAO.id(), WEDNESDAY).holding(proposed);

    assertThat(detector.substitute(other, JOAO.id(), joao, List.of()))
        .extracting(Conflict::code, Conflict::conflictingSubstitutionId)
        .containsExactly(tuple(ConflictCode.SUBSTITUTE_SCHEDULE_CONFLICT, proposed.id()));
  }
}
