package com.arturferreto.subdoc.substitution.domain;

import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CHEMISTRY_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.FRIDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.JOAO;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M1;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M3;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MARIA;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MARIA_ON_FRIDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MATH_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.NOW;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.WEDNESDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.inStatus;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.pending;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.swap;
import static org.assertj.core.api.Assertions.assertThat;

import com.arturferreto.subdoc.academic.domain.ClassId;
import com.arturferreto.subdoc.academic.domain.CourseId;
import com.arturferreto.subdoc.academic.domain.RecordAudit;
import com.arturferreto.subdoc.academic.domain.SubjectId;
import com.arturferreto.subdoc.academic.domain.SubjectOfferingId;
import com.arturferreto.subdoc.academic.domain.TeachingSchedule;
import com.arturferreto.subdoc.academic.domain.TeachingScheduleId;
import com.arturferreto.subdoc.identity.domain.UserId;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReleaseConflictsTest {

  private static final Person ANA = new Person(new UserId("ana"), "Ana Lima");

  private static final LessonRef PHYSICS_1 =
      new LessonRef(
          new SubjectOfferingId("c1__phys"),
          new CourseId("tii"),
          "Técnico em Informática",
          "TII",
          new ClassId("c1"),
          "1º Ano",
          2026,
          null,
          new SubjectId("phys"),
          "Física");

  private static final TeachingSchedule MARIAS_FRIDAY =
      lesson("l1", MARIA, MATH_2, M3, DayOfWeek.FRIDAY);

  private static final TeachingSchedule JOAOS_WEDNESDAY =
      lesson("l2", JOAO, CHEMISTRY_2, M1, DayOfWeek.WEDNESDAY);

  private final ConflictDetector detector = new ConflictDetector();

  private final Substitution waiting = swap("s1", CHEMISTRY_2, WEDNESDAY, MARIA_ON_FRIDAY, M1);

  private final Substitution confirmed = inStatus(waiting, SubstitutionStatus.CONFIRMED, MARIA);

  private static TeachingSchedule lesson(
      String id, Person teacher, LessonRef lesson, TimeSlotSnapshot slot, DayOfWeek weekday) {
    return new TeachingSchedule(
        new TeachingScheduleId(id),
        teacher.id(),
        lesson.offeringId(),
        slot.timeSlotId(),
        weekday,
        LocalDate.parse("2026-01-01"),
        null,
        lesson.classId(),
        lesson.courseId(),
        lesson.subjectId(),
        slot.range(),
        RecordAudit.created(new UserId("seed"), NOW));
  }

  private static Substitution anasLesson(String id, LocalDate date, TimeSlotSnapshot... slots) {
    return pending(id, ANA, PHYSICS_1, date, slots);
  }

  private static ScheduleLock teacherLock(Person teacher, LocalDate date, Substitution... held) {
    ScheduleLock lock = ScheduleLock.forTeacher(teacher.id(), date);
    for (Substitution s : held) {
      lock = lock.holding(s);
    }
    return lock;
  }

  private static ScheduleLock classLock(LessonRef lesson, LocalDate date, Substitution... held) {
    ScheduleLock lock = ScheduleLock.forClass(lesson.classId(), date);
    for (Substitution s : held) {
      lock = lock.holding(s);
    }
    return lock;
  }

  @Test
  void item4AConfirmedSwapFreesTheSwapTeachersLessonOnTheSwapSide() {
    Substitution covered = anasLesson("s2", FRIDAY, M3);

    assertThat(
            detector.substitute(
                covered, MARIA.id(), teacherLock(MARIA, FRIDAY, confirmed), List.of(MARIAS_FRIDAY)))
        .isEmpty();
    assertThat(
            detector.substitute(
                covered, MARIA.id(), teacherLock(MARIA, FRIDAY, waiting), List.of(MARIAS_FRIDAY)))
        .extracting(Conflict::code)
        .containsExactly(ConflictCode.SUBSTITUTE_REGULAR_CLASS_CONFLICT);
  }

  @Test
  void p42TheRequesterOfASwapStaysBusyAtTheOriginalTime() {
    Substitution covered = anasLesson("s2", WEDNESDAY, M1);

    assertThat(
            detector.substitute(
                covered,
                JOAO.id(),
                teacherLock(JOAO, WEDNESDAY, confirmed),
                List.of(JOAOS_WEDNESDAY)))
        .extracting(Conflict::code)
        .containsExactly(
            ConflictCode.SUBSTITUTE_SCHEDULE_CONFLICT,
            ConflictCode.SUBSTITUTE_REGULAR_CLASS_CONFLICT);
  }

  @Test
  void item5AReceivedLessonKeepsTheTeacherBusy() {
    Substitution covered = anasLesson("s2", WEDNESDAY, M1);

    assertThat(
            detector.substitute(
                covered, MARIA.id(), teacherLock(MARIA, WEDNESDAY, confirmed), List.of()))
        .extracting(Conflict::code)
        .containsExactly(ConflictCode.SUBSTITUTE_SCHEDULE_CONFLICT);
  }

  @Test
  void r3Arq04TheReceivedLessonMayBeGivenAway() {
    Substitution received = pending("s2", MARIA, MATH_2, WEDNESDAY, M1);

    assertThat(
            detector.requesterAndClass(
                received,
                teacherLock(MARIA, WEDNESDAY, confirmed),
                classLock(MATH_2, WEDNESDAY, confirmed)))
        .isEmpty();
    assertThat(
            detector.requesterAndClass(
                received,
                teacherLock(MARIA, WEDNESDAY, waiting),
                classLock(MATH_2, WEDNESDAY, waiting)))
        .extracting(Conflict::code)
        .containsExactly(ConflictCode.CLASS_SCHEDULE_CONFLICT);
  }

  @Test
  void r3Arq04ARangeBeyondTheReceivedLessonConflictsAsUsual() {
    Substitution longer = pending("s2", MARIA, MATH_2, WEDNESDAY, M1, M2);

    assertThat(
            detector.requesterAndClass(
                longer,
                teacherLock(MARIA, WEDNESDAY, confirmed),
                classLock(MATH_2, WEDNESDAY, confirmed)))
        .extracting(Conflict::code)
        .containsExactly(ConflictCode.CLASS_SCHEDULE_CONFLICT);
  }

  @Test
  void item6AnEntryReliesOnTheSwapThatFreedOrGaveItsTime() {
    Substitution covering =
        inStatus(anasLesson("s2", FRIDAY, M3), SubstitutionStatus.WAITING_CONFIRMATION, MARIA);
    Substitution received = pending("s3", MARIA, MATH_2, WEDNESDAY, M1);
    ScheduleLock fridayLock = teacherLock(MARIA, FRIDAY, confirmed);
    ScheduleLock wednesdayLock = teacherLock(MARIA, WEDNESDAY, confirmed);

    assertThat(reliance(covering, fridayLock)).containsExactly(confirmed.id());
    assertThat(reliance(received, wednesdayLock)).containsExactly(confirmed.id());
    assertThat(reliance(covering, teacherLock(MARIA, FRIDAY, waiting))).isEmpty();
    assertThat(reliance(confirmed, fridayLock)).isEmpty();
  }

  private static List<SubstitutionId> reliance(Substitution s, ScheduleLock lock) {
    return s.lockEntries().stream()
        .filter(entry -> s.lockIdOf(entry).equals(lock.id()))
        .map(entry -> AvailabilityReleasePolicy.reliesOn(entry, lock))
        .filter(id -> id != null)
        .distinct()
        .toList();
  }
}
