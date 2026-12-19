package com.arturferreto.subdoc.academic.application;

import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.ANA;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.BIA;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.COURSE;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.EARLY_LONG;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.FIRST;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.FIRST_YEAR;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.MATH;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.MATH_1;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.PHYSICS;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.PHYSICS_1;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.PHYSICS_2;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.SECOND;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.SECOND_YEAR;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.THIRD;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arturferreto.subdoc.academic.application.ListTeacherScheduleOccurrences.ScheduleOccurrence;
import com.arturferreto.subdoc.academic.application.ManageTeachingSchedules.LessonChange;
import com.arturferreto.subdoc.academic.application.ManageTeachingSchedules.NewTeachingSchedule;
import com.arturferreto.subdoc.academic.application.ManageTeachingSchedules.TeachingSchedulePatch;
import com.arturferreto.subdoc.academic.application.port.SubstitutionReferences;
import com.arturferreto.subdoc.academic.application.port.SubstitutionReferences.Asked;
import com.arturferreto.subdoc.academic.application.port.SubstitutionReferences.Commitment;
import com.arturferreto.subdoc.academic.application.port.SubstitutionReferences.LessonMove;
import com.arturferreto.subdoc.academic.domain.CalendarEvent;
import com.arturferreto.subdoc.academic.domain.CalendarEventId;
import com.arturferreto.subdoc.academic.domain.GridLock;
import com.arturferreto.subdoc.academic.domain.RecordKind;
import com.arturferreto.subdoc.academic.domain.ScheduleConflict;
import com.arturferreto.subdoc.academic.domain.ScheduleConflict.Side;
import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.academic.domain.TeachingSchedule;
import com.arturferreto.subdoc.academic.domain.TeachingScheduleId;
import com.arturferreto.subdoc.academic.domain.TimeSlot;
import com.arturferreto.subdoc.academic.domain.TimeSlotId;
import com.arturferreto.subdoc.academic.domain.TimetableFixtures;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.maintenance.domain.MaintenanceTask;
import com.arturferreto.subdoc.maintenance.domain.Selector;
import com.arturferreto.subdoc.maintenance.domain.Selector.Field;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.Patch;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class TimetableUseCasesTest {

  private static final Instant NOW = Instant.parse("2026-10-14T12:00:00Z");
  private static final CurrentUser ADMIN =
      new CurrentUser(new UserId("adm"), Role.ADMIN, "adm@school.example");
  private static final Teacher LEO = new Teacher(new UserId("leo"), "Leo", Role.ADMIN, true, 0);

  private final InMemoryAcademicStore store = new InMemoryAcademicStore();
  private final Clock clock = Clock.fixed(NOW, ZoneId.of("UTC"));
  private final ManageTeachingSchedules lessons =
      new ManageTeachingSchedules(store, FixedSubstitutionReferences.NONE, clock);
  private final ListTeacherScheduleOccurrences occurrences =
      new ListTeacherScheduleOccurrences(store, FixedSubstitutionReferences.NONE);

  @BeforeEach
  void seed() {
    store.add(COURSE);
    store.add(FIRST_YEAR);
    store.add(SECOND_YEAR);
    store.add(PHYSICS);
    store.add(MATH);
    store.add(PHYSICS_1);
    store.add(MATH_1);
    store.add(PHYSICS_2);
    store.add(FIRST);
    store.add(SECOND);
    store.add(THIRD);
    store.add(EARLY_LONG);
    store.add(ANA);
    store.add(BIA);
    store.add(LEO);
  }

  @Test
  void aLessonIsSavedWithItsLocksAndCountsForItsTeacher() {
    LessonChange change =
        lessons.create(ADMIN, lesson("ana", PHYSICS_1.id().value(), "t1", "MONDAY"));

    TeachingSchedule lesson = change.lesson();
    assertThat(change.reviewFlaggedCount()).isZero();
    assertThat(store.lesson(lesson.id())).contains(lesson);
    assertThat(store.gridLock("teacher_ana_MONDAY").orElseThrow().entries())
        .containsExactly(lesson.lockEntry());
    assertThat(store.gridLock("class_k1_MONDAY").orElseThrow().entries())
        .containsExactly(lesson.lockEntry());
    assertThat(store.teacher(ANA.id()).orElseThrow().activeScheduleCount()).isEqualTo(1);
  }

  @Test
  void m12EachChangeOfALessonRevalidatesTheSubstitutionsOfItsTeacherAndClassOnItsWeekday() {
    ManageTeachingSchedules revalidating =
        new ManageTeachingSchedules(store, new FixedSubstitutionReferences(2, false), clock);

    LessonChange created =
        revalidating.create(ADMIN, lesson("ana", PHYSICS_1.id().value(), "t1", "MONDAY"));
    TeachingScheduleId id = created.lesson().id();
    LessonChange unchanged =
        revalidating.update(
            ADMIN,
            id,
            1,
            new TeachingSchedulePatch(Patch.absent(), Patch.absent(), Patch.absent()));
    revalidating.update(
        ADMIN, id, 1, new TeachingSchedulePatch(Patch.absent(), Patch.absent(), Patch.of(false)));

    assertThat(created.reviewFlaggedCount()).isEqualTo(2);
    assertThat(unchanged.reviewFlaggedCount()).isZero();
    List<Selector> selectors =
        List.of(
            Selector.where(Field.PARTICIPANT, "ana").and(Field.WEEKDAY, "MONDAY"),
            Selector.where(Field.CLASS, FIRST_YEAR.id().value()).and(Field.WEEKDAY, "MONDAY"));
    assertThat(store.tasks())
        .extracting(task -> task.selectors())
        .containsExactly(selectors, selectors);
  }

  @Test
  void aRevalidationThatFailsAfterTheCommitLeavesTheTaskPendingAndTheLessonSaved() {
    SubstitutionReferences failing =
        new SubstitutionReferences() {
          @Override
          public long openFutureSubstitutionsUsing(List<Selector> selectors) {
            return 0;
          }

          @Override
          public boolean anySubstitutionUses(RecordKind kind, String id) {
            return false;
          }

          @Override
          public long revalidate(MaintenanceTask task) {
            throw new IllegalStateException("Firestore unavailable");
          }

          @Override
          public List<LessonMove> lessonMoves(UserId teacherId, LocalDate from, LocalDate to) {
            return List.of();
          }

          @Override
          public List<Asked> asked(UserId teacherId, LocalDate from, LocalDate to) {
            return List.of();
          }

          @Override
          public List<Commitment> commitments(UserId teacherId, LocalDate from, LocalDate to) {
            return List.of();
          }
        };

    LessonChange created =
        new ManageTeachingSchedules(store, failing, clock)
            .create(ADMIN, lesson("ana", PHYSICS_1.id().value(), "t1", "MONDAY"));

    assertThat(created.reviewFlaggedCount()).isZero();
    assertThat(store.lesson(created.lesson().id())).isPresent();
    assertThat(store.tasks())
        .singleElement()
        .extracting(MaintenanceTask::status)
        .isEqualTo(MaintenanceTask.Status.PENDING);
  }

  @Test
  void theFirstLessonMarksItsTimeSlotWithoutANewVersion() {
    assertThat(FIRST.inTimetable()).isFalse();

    lessons.create(ADMIN, lesson("ana", PHYSICS_1.id().value(), "t1", "MONDAY"));

    TimeSlot marked = store.timeSlots().get(FIRST.id());
    assertThat(marked.inTimetable()).isTrue();
    assertThat(marked.audit()).isEqualTo(FIRST.audit());
  }

  @Test
  void aStaleLockEntryWithoutItsLessonIsPruned() {
    TeachingSchedule ghost = TimetableFixtures.lesson("ghost", BIA, PHYSICS_1, FIRST, "MONDAY");
    store.add(GridLock.empty("class_k1_MONDAY").with(ghost.lockEntry()));

    LessonChange ana = lessons.create(ADMIN, lesson("ana", PHYSICS_1.id().value(), "t1", "MONDAY"));

    assertThat(store.gridLock("class_k1_MONDAY").orElseThrow().entries())
        .containsExactly(ana.lesson().lockEntry());
  }

  @Test
  void theSameTeacherInTwoClassesAtTheSameTimeIsATeacherConflict() {
    lessons.create(ADMIN, lesson("ana", PHYSICS_1.id().value(), "t1", "MONDAY"));

    List<ScheduleConflict> conflicts =
        conflicts(
            () -> lessons.create(ADMIN, lesson("ana", PHYSICS_2.id().value(), "t9", "MONDAY")));

    assertThat(conflicts).hasSize(1);
    ScheduleConflict conflict = conflicts.getFirst();
    assertThat(conflict.side()).isEqualTo(Side.TEACHER);
    assertThat(conflict.teacherName()).isEqualTo("Ana");
    assertThat(conflict.className()).isEqualTo("1º Ano");
    assertThat(conflict.subjectName()).isEqualTo("Física");
    assertThat(conflict.timeSlotName()).isEqualTo("1º período");
    assertThat(conflict.weekday()).isEqualTo(DayOfWeek.MONDAY);
    assertThat(store.teacher(ANA.id()).orElseThrow().activeScheduleCount()).isEqualTo(1);
  }

  @Test
  void twoTeachersInTheSameClassAtTheSameTimeIsAClassConflict() {
    lessons.create(ADMIN, lesson("ana", PHYSICS_1.id().value(), "t1", "MONDAY"));

    List<ScheduleConflict> conflicts =
        conflicts(() -> lessons.create(ADMIN, lesson("bia", MATH_1.id().value(), "t1", "MONDAY")));

    assertThat(conflicts).extracting(ScheduleConflict::side).containsExactly(Side.CLASS);
    assertThat(conflicts.getFirst().teacherName()).isEqualTo("Ana");
  }

  @Test
  void validityPeriodsThatDoNotCrossDoNotConflict() {
    lessons.create(
        ADMIN, lesson("ana", PHYSICS_1.id().value(), "t1", "MONDAY", null, "2026-07-31"));

    LessonChange second =
        lessons.create(
            ADMIN, lesson("bia", MATH_1.id().value(), "t1", "MONDAY", "2026-08-01", null));

    assertThat(second.lesson().validFrom()).isEqualTo("2026-08-01");
    assertThat(lessons.create(ADMIN, lesson("ana", PHYSICS_1.id().value(), "t2", "MONDAY")))
        .isNotNull();
    assertThat(lessons.create(ADMIN, lesson("ana", PHYSICS_1.id().value(), "t1", "TUESDAY")))
        .isNotNull();
  }

  @Test
  void theLessonsOfAnInactiveTeacherDoNotBlockTheClass() {
    lessons.create(ADMIN, lesson("ana", PHYSICS_1.id().value(), "t1", "MONDAY"));
    store.add(new Teacher(ANA.id(), "Ana", Role.TEACHER, false, 1));

    LessonChange bia = lessons.create(ADMIN, lesson("bia", PHYSICS_1.id().value(), "t1", "MONDAY"));

    assertThat(bia.lesson().teacherId()).isEqualTo(BIA.id());
  }

  @Test
  void referencesMustExistAndBeActive() {
    assertField(
        () -> lessons.create(ADMIN, lesson("ghost", PHYSICS_1.id().value(), "t1", "MONDAY")),
        "teacher_id",
        FieldErrorCode.INVALID_VALUE);
    assertField(
        () -> lessons.create(ADMIN, lesson("ana", "k9__s1", "t1", "MONDAY")),
        "subject_offering_id",
        FieldErrorCode.INVALID_VALUE);
    assertField(
        () -> lessons.create(ADMIN, lesson("ana", PHYSICS_1.id().value(), null, "MONDAY")),
        "time_slot_id",
        FieldErrorCode.REQUIRED);
    store.add(new Teacher(BIA.id(), "Bia", Role.TEACHER, false, 0));
    assertCode(
        () -> lessons.create(ADMIN, lesson("bia", PHYSICS_1.id().value(), "t1", "MONDAY")),
        ProblemCode.INACTIVE_REFERENCE);
  }

  @Test
  void anAdminWithALessonCanSubstituteUntilTheLastOneIsDeactivated() {
    assertThat(LEO.canSubstitute()).isFalse();
    LessonChange first =
        lessons.create(ADMIN, lesson("leo", PHYSICS_1.id().value(), "t1", "MONDAY"));
    LessonChange second =
        lessons.create(ADMIN, lesson("leo", PHYSICS_1.id().value(), "t2", "MONDAY"));
    assertThat(store.teacher(LEO.id()).orElseThrow().canSubstitute()).isTrue();

    lessons.update(ADMIN, first.lesson().id(), 1, active(false));
    assertThat(store.teacher(LEO.id()).orElseThrow().activeScheduleCount()).isEqualTo(1);
    assertThat(store.teacher(LEO.id()).orElseThrow().canSubstitute()).isTrue();

    lessons.update(ADMIN, second.lesson().id(), 1, active(false));
    Teacher leo = store.teacher(LEO.id()).orElseThrow();
    assertThat(leo.activeScheduleCount()).isZero();
    assertThat(leo.hasSchedule()).isFalse();
    assertThat(leo.canSubstitute()).isFalse();
    assertThat(store.gridLock("teacher_leo_MONDAY").orElseThrow().entries()).isEmpty();
  }

  @Test
  void aTeacherWithoutLessonsCanSubstitute() {
    assertThat(BIA.canSubstitute()).isTrue();
    assertThat(BIA.hasSchedule()).isFalse();
  }

  @Test
  void reactivatingOrMovingALessonChecksTheOverlapsAgain() {
    LessonChange ana = lessons.create(ADMIN, lesson("ana", PHYSICS_1.id().value(), "t1", "MONDAY"));
    lessons.update(ADMIN, ana.lesson().id(), 1, active(false));
    LessonChange bia = lessons.create(ADMIN, lesson("bia", PHYSICS_1.id().value(), "t1", "MONDAY"));

    assertThat(conflicts(() -> lessons.update(ADMIN, ana.lesson().id(), 2, active(true))))
        .extracting(ScheduleConflict::side)
        .containsExactly(Side.CLASS);
    lessons.update(
        ADMIN,
        bia.lesson().id(),
        1,
        new TeachingSchedulePatch(Patch.absent(), Patch.of("2026-07-31"), Patch.absent()));
    assertThat(
            conflicts(
                () ->
                    lessons.update(
                        ADMIN,
                        ana.lesson().id(),
                        2,
                        new TeachingSchedulePatch(
                            Patch.of("2026-07-01"), Patch.absent(), Patch.of(true)))))
        .hasSize(1);

    TeachingSchedule reactivated =
        lessons
            .update(
                ADMIN,
                ana.lesson().id(),
                2,
                new TeachingSchedulePatch(Patch.of("2026-08-01"), Patch.absent(), Patch.of(true)))
            .lesson();
    assertThat(reactivated.active()).isTrue();
    assertThat(store.teacher(ANA.id()).orElseThrow().activeScheduleCount()).isEqualTo(1);
    assertThat(store.gridLock("class_k1_MONDAY").orElseThrow().entries()).hasSize(2);
  }

  @Test
  void reactivatingALessonOfAnInactiveTimeSlotIsAnInactiveReference() {
    LessonChange ana = lessons.create(ADMIN, lesson("ana", PHYSICS_1.id().value(), "t1", "MONDAY"));
    lessons.update(ADMIN, ana.lesson().id(), 1, active(false));
    store.add(FIRST.deactivate(ADMIN.id(), NOW));

    assertCode(
        () -> lessons.update(ADMIN, ana.lesson().id(), 2, active(true)),
        ProblemCode.INACTIVE_REFERENCE);
  }

  @Test
  void theOccurrencesGroupConsecutivePeriodsAndFollowTheCalendar() {
    lessons.create(ADMIN, lesson("ana", PHYSICS_1.id().value(), "t1", "MONDAY"));
    lessons.create(ADMIN, lesson("ana", PHYSICS_1.id().value(), "t2", "MONDAY"));
    lessons.create(ADMIN, lesson("ana", MATH_1.id().value(), "t3", "MONDAY"));
    lessons.create(ADMIN, lesson("ana", PHYSICS_2.id().value(), "t1", "TUESDAY"));
    store.add(event("e1", "SCHOOL_SATURDAY", "2026-10-24", "2026-10-24", "MONDAY"));
    store.add(event("e2", "HOLIDAY", "2026-10-26", "2026-10-26", null));

    List<ScheduleOccurrence> week = occurrences.list("ana", "2026-10-19", "2026-10-26", null);

    assertThat(week)
        .extracting(
            o ->
                o.date().toString() + " " + o.offering().subjectName() + " " + o.timeSlots().size())
        .containsExactly(
            "2026-10-19 Física 2",
            "2026-10-19 Matemática 1",
            "2026-10-20 Física 1",
            "2026-10-24 Física 2",
            "2026-10-24 Matemática 1");
    ScheduleOccurrence first = week.getFirst();
    assertThat(first.courseName()).isEqualTo("Informática");
    assertThat(first.offering().className()).isEqualTo("1º Ano");
    assertThat(first.timeSlots())
        .extracting(TimeSlot::name)
        .containsExactly("1º período", "2º período");
    assertThat(occurrences.list("ana", "2026-10-19", "2026-10-26", "k2"))
        .extracting(o -> o.date())
        .containsExactly(LocalDate.parse("2026-10-20"));
  }

  @Test
  void p42AndP43AConfirmedSwapMovesTheOccurrences() {
    lessons.create(ADMIN, lesson("ana", PHYSICS_1.id().value(), "t1", "MONDAY"));
    LocalDate monday = LocalDate.parse("2026-10-19");
    ListTeacherScheduleOccurrences moved =
        new ListTeacherScheduleOccurrences(
            store,
            new FixedSubstitutionReferences(
                0,
                false,
                List.of(
                    new LessonMove(monday, PHYSICS_1.id(), new TimeSlotId("t1"), false),
                    new LessonMove(monday, MATH_1.id(), new TimeSlotId("t3"), true))));

    assertThat(moved.list("ana", "2026-10-19", "2026-10-26", null))
        .extracting(
            o ->
                o.date()
                    + " "
                    + o.offering().subjectName()
                    + " "
                    + o.timeSlots().getFirst().id().value())
        .containsExactly("2026-10-19 Matemática t3", "2026-10-26 Física t1");
  }

  @Test
  void anOccurrenceTheTeacherAlreadyAskedForCarriesItsSubstitution() {
    lessons.create(ADMIN, lesson("ana", PHYSICS_1.id().value(), "t1", "MONDAY"));
    lessons.create(ADMIN, lesson("ana", PHYSICS_1.id().value(), "t2", "MONDAY"));
    ListTeacherScheduleOccurrences asked =
        new ListTeacherScheduleOccurrences(
            store,
            new FixedSubstitutionReferences(
                0,
                false,
                List.of(),
                List.of(new Asked(LocalDate.parse("2026-10-19"), new TimeSlotId("t2"), "s9")),
                List.of()));

    assertThat(asked.list("ana", "2026-10-19", "2026-10-26", null))
        .extracting(o -> o.date() + " " + o.openSubstitutionId())
        .containsExactly("2026-10-19 s9", "2026-10-26 null");
  }

  @Test
  void theCommitmentsAreOnesOwnOrAnAdminsView() {
    Commitment commitment =
        new Commitment(
            "s7",
            "CONFIRMED",
            "MAIN",
            LocalDate.parse("2026-10-20"),
            FIRST.range(),
            "Física",
            "1º Ano",
            "Bia");
    ListTeacherScheduleOccurrences committed =
        new ListTeacherScheduleOccurrences(
            store,
            new FixedSubstitutionReferences(0, false, List.of(), List.of(), List.of(commitment)));
    CurrentUser ana = new CurrentUser(new UserId("ana"), Role.TEACHER, "ana@x");
    CurrentUser bia = new CurrentUser(new UserId("bia"), Role.TEACHER, "bia@x");
    CurrentUser admin = ADMIN;

    assertThat(committed.commitments(ana, "ana", "2026-10-19", "2026-10-26"))
        .containsExactly(commitment);
    assertThat(committed.commitments(admin, "ana", "2026-10-19", "2026-10-26"))
        .containsExactly(commitment);
    assertCode(
        () -> committed.commitments(bia, "ana", "2026-10-19", "2026-10-26"), ProblemCode.FORBIDDEN);
  }

  @Test
  void theOccurrencesNeedValidDatesOfAtMostThirtyDays() {
    assertField(
        () -> occurrences.list("ana", "2026-10-19", "2026-11-18", null),
        "date_to",
        FieldErrorCode.INVALID_VALUE);
    assertThat(occurrences.list("ana", "2026-10-19", "2026-11-17", null)).isEmpty();
    assertField(
        () -> occurrences.list("ana", "2026-10-19", "2026-10-18", null),
        "date_to",
        FieldErrorCode.START_NOT_BEFORE_END);
    assertField(
        () -> occurrences.list("ana", null, "2026-10-18", null),
        "date_from",
        FieldErrorCode.REQUIRED);
    assertField(
        () -> occurrences.list("ana", "19/10/2026", "2026-10-18", null),
        "date_from",
        FieldErrorCode.INVALID_FORMAT);
    assertCode(
        () -> occurrences.list("ghost", "2026-10-19", "2026-10-19", null), ProblemCode.NOT_FOUND);
  }

  private static NewTeachingSchedule lesson(
      String teacher, String offering, String timeSlot, String weekday) {
    return lesson(teacher, offering, timeSlot, weekday, null, null);
  }

  private static NewTeachingSchedule lesson(
      String teacher,
      String offering,
      String timeSlot,
      String weekday,
      String validFrom,
      String validUntil) {
    return new NewTeachingSchedule(teacher, offering, timeSlot, weekday, validFrom, validUntil);
  }

  private static TeachingSchedulePatch active(boolean active) {
    return new TeachingSchedulePatch(Patch.absent(), Patch.absent(), Patch.of(active));
  }

  private static CalendarEvent event(
      String id, String type, String start, String end, String followsWeekday) {
    return CalendarEvent.create(
        new CalendarEventId(id), type, start, end, "Evento", followsWeekday, ADMIN.id(), NOW);
  }

  private static List<ScheduleConflict> conflicts(ThrowingCallable call) {
    try {
      call.call();
    } catch (TeachingScheduleConflictException e) {
      assertThat(e.code()).isEqualTo(ProblemCode.TEACHING_SCHEDULE_CONFLICT);
      return e.conflicts();
    } catch (Throwable e) {
      throw new AssertionError("Expected a timetable conflict", e);
    }
    throw new AssertionError("Expected a timetable conflict");
  }

  private static void assertCode(ThrowingCallable call, ProblemCode code) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(DomainException.class, ex -> assertThat(ex.code()).isEqualTo(code));
  }

  private static void assertField(ThrowingCallable call, String field, FieldErrorCode code) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> {
              assertThat(ex.code()).isEqualTo(ProblemCode.VALIDATION_ERROR);
              assertThat(ex.violations().getFirst().field()).isEqualTo(field);
              assertThat(ex.violations().getFirst().code()).isEqualTo(code);
            });
  }
}
