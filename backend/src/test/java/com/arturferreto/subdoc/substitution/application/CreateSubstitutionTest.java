package com.arturferreto.subdoc.substitution.application;

import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.COURSE;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.FIRST;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.FIRST_YEAR;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.FOURTH;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.MATH;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.MATH_1;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.PHYSICS;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.PHYSICS_1;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.SECOND;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.THIRD;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.lesson;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CLOCK;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import com.arturferreto.subdoc.academic.application.InMemoryAcademicStore;
import com.arturferreto.subdoc.academic.domain.CalendarEvent;
import com.arturferreto.subdoc.academic.domain.CalendarEventId;
import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.shared.domain.Patch;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import com.arturferreto.subdoc.substitution.application.CreateSubstitution.NewSubstitution;
import com.arturferreto.subdoc.substitution.domain.Conflict;
import com.arturferreto.subdoc.substitution.domain.ConflictCode;
import com.arturferreto.subdoc.substitution.domain.LockEntry;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionEventType;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CreateSubstitutionTest {

  private static final String TODAY = "2026-10-14";

  private static final String KEY = "6f1c8f0e-8a1e-4b7e-9d0f-2f8a1c3b4d5e";

  private static final Teacher ANA =
      new Teacher(new UserId("ana"), "Ana Lima", Role.TEACHER, true, 4);
  private static final Teacher BIA =
      new Teacher(new UserId("bia"), "Bia Reis", Role.TEACHER, true, 1);
  private static final Teacher DIRECTOR =
      new Teacher(new UserId("dir"), "Dora Diretora", Role.ADMIN, true, 0);

  private static final CurrentUser AS_ANA = new CurrentUser(ANA.id(), Role.TEACHER, "ana@x");
  private static final CurrentUser AS_BIA = new CurrentUser(BIA.id(), Role.TEACHER, "bia@x");
  private static final CurrentUser AS_DIRECTOR =
      new CurrentUser(DIRECTOR.id(), Role.ADMIN, "dir@x");

  private static final UserId ADMIN = new UserId("seed-admin");

  private final InMemoryAcademicStore academic = new InMemoryAcademicStore();
  private final InMemorySubstitutionStore store =
      new InMemorySubstitutionStore(academic::findTeacher);
  private final CreateSubstitution create = new CreateSubstitution(store, academic, CLOCK);

  @BeforeEach
  void seed() {
    academic.add(COURSE);
    academic.add(FIRST_YEAR);
    academic.add(PHYSICS);
    academic.add(MATH);
    academic.add(PHYSICS_1);
    academic.add(MATH_1);
    List.of(FIRST, SECOND, THIRD, FOURTH).forEach(academic::add);
    List.of(ANA, BIA, DIRECTOR).forEach(academic::add);
    academic.add(lesson("l1", ANA, PHYSICS_1, FIRST, "WEDNESDAY"));
    academic.add(lesson("l2", ANA, PHYSICS_1, SECOND, "WEDNESDAY"));
    academic.add(lesson("l4", ANA, PHYSICS_1, FOURTH, "WEDNESDAY"));
    academic.add(lesson("l3", BIA, MATH_1, THIRD, "WEDNESDAY"));
    store.name(ANA.id(), ANA.name());
    store.name(BIA.id(), BIA.name());
  }

  private static NewSubstitution request(
      String requesterId, String offering, String date, List<String> slots) {
    return new NewSubstitution(
        requesterId,
        offering,
        date,
        slots,
        "Consulta médica",
        "ACTIVITY_APPLICATION",
        true,
        null,
        null);
  }

  private static NewSubstitution physics(String... slots) {
    return request(null, PHYSICS_1.id().value(), TODAY, List.of(slots));
  }

  private static NewSubstitution onBehalfOf(Teacher requester, NewSubstitution r) {
    return new NewSubstitution(
        requester.id().value(),
        r.subjectOfferingId(),
        r.substitutionDate(),
        r.timeSlotIds(),
        r.justification(),
        r.substitutionType(),
        r.hasActivityDeclaration(),
        r.substituteTeacherId(),
        r.classSwap());
  }

  private static NewSubstitution justified(String justification, NewSubstitution r) {
    return new NewSubstitution(
        r.requesterId(),
        r.subjectOfferingId(),
        r.substitutionDate(),
        r.timeSlotIds(),
        justification,
        r.substitutionType(),
        r.hasActivityDeclaration(),
        r.substituteTeacherId(),
        r.classSwap());
  }

  private static void assertProblem(
      ThrowingCallable call, ProblemCode code, String field, FieldErrorCode fieldCode) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> {
              assertThat(ex.code()).isEqualTo(code);
              if (field != null) {
                assertThat(ex.violations())
                    .extracting(FieldViolation::field, FieldViolation::code)
                    .contains(tuple(field, fieldCode));
              }
            });
  }

  @Test
  void aTeacherCreatesForTheirOwnLessonInPendingSubstitute() {
    Substitution created = create.create(AS_ANA, null, physics("t1"));

    assertThat(created.status()).isEqualTo(SubstitutionStatus.PENDING_SUBSTITUTE);
    assertThat(created.requester().id()).isEqualTo(ANA.id());
    assertThat(created.createdBy().id()).isEqualTo(ANA.id());
    assertThat(created.lesson().subjectName()).isEqualTo("Física");
    assertThat(created.lesson().courseAcronym()).isEqualTo("INF");
    assertThat(created.readerIds()).containsExactly(ANA.id());
    assertThat(store.find(created.id())).contains(created);
    assertThat(store.events())
        .extracting(e -> e.type(), e -> e.substitutionId())
        .containsExactly(tuple(SubstitutionEventType.CREATED, created.id()));
    assertThat(store.lock("teacher_ana_2026-10-14").orElseThrow().entries())
        .extracting(LockEntry::substitutionId)
        .containsExactly(created.id());
    assertThat(store.lock("class_k1_2026-10-14").orElseThrow().entries()).hasSize(1);
  }

  @Test
  void aTeacherDoesNotCreateForAnotherTeacher() {
    assertProblem(
        () -> create.create(AS_BIA, null, onBehalfOf(ANA, physics("t1"))),
        ProblemCode.FORBIDDEN_REQUESTER,
        null,
        null);
  }

  @Test
  void anAdminCreatesOnBehalfOfATeacherAndDeclares() {
    Substitution created = create.create(AS_DIRECTOR, null, onBehalfOf(ANA, physics("t1")));

    assertThat(created.requester().id()).isEqualTo(ANA.id());
    assertThat(created.createdBy().id()).isEqualTo(DIRECTOR.id());
    assertThat(created.createdBy().name()).isEqualTo("Dora Diretora");
    assertThat(created.activityDeclaredById()).isEqualTo(DIRECTOR.id());
    assertThat(created.justification().value()).isEqualTo("Consulta médica");
  }

  @Test
  void onlyLessonsOfTheRequesterOnThatDate() {
    assertProblem(
        () -> create.create(AS_ANA, null, request(null, MATH_1.id().value(), TODAY, List.of("t3"))),
        ProblemCode.LESSON_NOT_IN_REQUESTER_SCHEDULE,
        "subject_offering_id",
        FieldErrorCode.LESSON_NOT_IN_REQUESTER_SCHEDULE);
    assertProblem(
        () -> create.create(AS_ANA, null, physics("t1", "t3")),
        ProblemCode.LESSON_NOT_IN_REQUESTER_SCHEDULE,
        "time_slot_ids",
        FieldErrorCode.LESSON_NOT_IN_REQUESTER_SCHEDULE);
    assertProblem(
        () ->
            create.create(
                AS_ANA, null, request(null, PHYSICS_1.id().value(), "2026-10-15", List.of("t1"))),
        ProblemCode.LESSON_NOT_IN_REQUESTER_SCHEDULE,
        "subject_offering_id",
        FieldErrorCode.LESSON_NOT_IN_REQUESTER_SCHEDULE);
    assertProblem(
        () ->
            create.create(
                AS_DIRECTOR,
                null,
                request(ANA.id().value(), MATH_1.id().value(), TODAY, List.of("t3"))),
        ProblemCode.LESSON_NOT_IN_REQUESTER_SCHEDULE,
        "subject_offering_id",
        FieldErrorCode.LESSON_NOT_IN_REQUESTER_SCHEDULE);
  }

  @Test
  void aDateBeforeTodayIsBlockedAndTodayIsAllowed() {
    assertProblem(
        () ->
            create.create(
                AS_ANA, null, request(null, PHYSICS_1.id().value(), "2026-10-07", List.of("t1"))),
        ProblemCode.DATE_IN_PAST,
        "substitution_date",
        FieldErrorCode.DATE_IN_PAST);
    assertThat(create.create(AS_ANA, null, physics("t1")).date()).hasToString(TODAY);
  }

  @Test
  void aHolidayOrAnOrdinarySaturdayIsNotASchoolDay() {
    academic.add(
        CalendarEvent.create(
            new CalendarEventId("h1"),
            "HOLIDAY",
            "2026-10-21",
            "2026-10-21",
            "Feriado",
            null,
            ADMIN,
            Instant.parse("2026-10-01T12:00:00Z")));

    assertProblem(
        () ->
            create.create(
                AS_ANA, null, request(null, PHYSICS_1.id().value(), "2026-10-21", List.of("t1"))),
        ProblemCode.NON_SCHOOL_DAY,
        "substitution_date",
        FieldErrorCode.NON_SCHOOL_DAY);
    assertProblem(
        () ->
            create.create(
                AS_ANA, null, request(null, PHYSICS_1.id().value(), "2026-10-17", List.of("t1"))),
        ProblemCode.NON_SCHOOL_DAY,
        "substitution_date",
        FieldErrorCode.NON_SCHOOL_DAY);
  }

  @Test
  void aSchoolSaturdayFollowsTheChosenWeekday() {
    academic.add(
        CalendarEvent.create(
            new CalendarEventId("e1"),
            "SCHOOL_SATURDAY",
            "2026-10-17",
            "2026-10-17",
            "Reposição",
            "WEDNESDAY",
            ADMIN,
            Instant.parse("2026-10-01T12:00:00Z")));

    Substitution created =
        create.create(
            AS_ANA, null, request(null, PHYSICS_1.id().value(), "2026-10-17", List.of("t1")));

    assertThat(created.date()).hasToString("2026-10-17");
  }

  @Test
  void theRequesterMustBeActiveAndEligible() {
    academic.add(new Teacher(BIA.id(), BIA.name(), Role.TEACHER, false, 1));
    assertProblem(
        () ->
            create.create(
                AS_DIRECTOR,
                null,
                request(BIA.id().value(), MATH_1.id().value(), TODAY, List.of("t3"))),
        ProblemCode.REQUESTER_NOT_ELIGIBLE,
        "requester_id",
        FieldErrorCode.REQUESTER_NOT_ELIGIBLE);
    assertProblem(
        () -> create.create(AS_DIRECTOR, null, physics("t1")),
        ProblemCode.REQUESTER_NOT_ELIGIBLE,
        "requester_id",
        FieldErrorCode.REQUESTER_NOT_ELIGIBLE);
  }

  @Test
  void severalTimeSlotsConsecutiveOrNot() {
    assertThat(create.create(AS_ANA, null, physics("t4", "t1")).timeSlots())
        .extracting(slot -> slot.timeSlotId().value())
        .containsExactly("t1", "t4");
    assertProblem(
        () -> create.create(AS_ANA, null, physics("t2", "t2")),
        ProblemCode.VALIDATION_ERROR,
        "time_slot_ids[1]",
        FieldErrorCode.DUPLICATE_TIME_SLOT);
    assertProblem(
        () -> create.create(AS_ANA, null, physics()),
        ProblemCode.VALIDATION_ERROR,
        "time_slot_ids",
        FieldErrorCode.REQUIRED);
  }

  @Test
  void theJustificationIsRequiredWithUpTo255Characters() {
    assertProblem(
        () -> create.create(AS_ANA, null, justified("   ", physics("t1"))),
        ProblemCode.VALIDATION_ERROR,
        "justification",
        FieldErrorCode.REQUIRED);
    assertProblem(
        () -> create.create(AS_ANA, null, justified("a".repeat(256), physics("t1"))),
        ProblemCode.VALIDATION_ERROR,
        "justification",
        FieldErrorCode.MAX_LENGTH);
    assertThat(
            create
                .create(AS_ANA, null, justified("é".repeat(255), physics("t1")))
                .justification()
                .value())
        .hasSize(255);
  }

  @Test
  void theDeclarationIsRequired() {
    NewSubstitution undeclared =
        new NewSubstitution(
            null,
            PHYSICS_1.id().value(),
            TODAY,
            List.of("t1"),
            "x",
            "ACTIVITY_APPLICATION",
            false,
            null,
            null);

    assertProblem(
        () -> create.create(AS_ANA, null, undeclared),
        ProblemCode.VALIDATION_ERROR,
        "has_activity_declaration",
        FieldErrorCode.ACTIVITY_DECLARATION_REQUIRED);
  }

  @Test
  void aSubstituteIsAcceptedAndOnlyASwapHasASwapSide() {
    NewSubstitution withSubstitute =
        new NewSubstitution(
            null,
            PHYSICS_1.id().value(),
            TODAY,
            List.of("t1"),
            "x",
            "ACTIVITY_APPLICATION",
            true,
            BIA.id().value(),
            null);
    NewSubstitution activityWithSwap =
        new NewSubstitution(
            null,
            PHYSICS_1.id().value(),
            TODAY,
            List.of("t1"),
            "x",
            "ACTIVITY_APPLICATION",
            true,
            null,
            new CreateSubstitution.SwapInput(
                BIA.id().value(), MATH_1.id().value(), TODAY, List.of("t3")));
    NewSubstitution swapWithoutSide =
        new NewSubstitution(
            null,
            PHYSICS_1.id().value(),
            TODAY,
            List.of("t1"),
            "x",
            "CLASS_SWAP",
            null,
            BIA.id().value(),
            null);
    NewSubstitution malformedSide =
        new NewSubstitution(
            null,
            PHYSICS_1.id().value(),
            TODAY,
            List.of("t1"),
            "x",
            "CLASS_SWAP",
            null,
            null,
            new CreateSubstitution.SwapInput(null, "bad/id", "16/10", List.of()));

    assertThat(create.create(AS_ANA, null, withSubstitute).status())
        .isEqualTo(
            com.arturferreto.subdoc.substitution.domain.SubstitutionStatus.WAITING_CONFIRMATION);
    assertViolations(
        () -> create.create(AS_ANA, null, activityWithSwap),
        tuple("class_swap", FieldErrorCode.INVALID_VALUE));
    assertViolations(
        () -> create.create(AS_ANA, null, swapWithoutSide),
        tuple("substitute_teacher_id", FieldErrorCode.INVALID_VALUE),
        tuple("class_swap", FieldErrorCode.REQUIRED));
    assertViolations(
        () -> create.create(AS_ANA, null, malformedSide),
        tuple("class_swap.swap_teacher_id", FieldErrorCode.REQUIRED),
        tuple("class_swap.swap_subject_offering_id", FieldErrorCode.INVALID_FORMAT),
        tuple("class_swap.swap_date", FieldErrorCode.INVALID_FORMAT),
        tuple("class_swap.swap_time_slot_ids", FieldErrorCode.REQUIRED));
  }

  private static void assertViolations(
      ThrowingCallable call, org.assertj.core.groups.Tuple... expected) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(
            DomainException.class,
            ex ->
                assertThat(ex.violations())
                    .extracting(FieldViolation::field, FieldViolation::code)
                    .containsExactlyInAnyOrder(expected));
  }

  @Test
  void theSameLessonTwiceIsADuplicateWithTheNames() {
    Substitution first = create.create(AS_ANA, null, physics("t1", "t2"));

    assertThatThrownBy(() -> create.create(AS_ANA, null, physics("t2")))
        .isInstanceOfSatisfying(
            ScheduleConflictException.class,
            ex -> {
              assertThat(ex.code()).isEqualTo(ProblemCode.SCHEDULE_CONFLICT);
              assertThat(ex.conflicts())
                  .extracting(Conflict::code, Conflict::conflictingSubstitutionId)
                  .containsExactly(tuple(ConflictCode.DUPLICATE_SUBSTITUTION, first.id()));
              @SuppressWarnings("unchecked")
              Map<String, Object> item =
                  ((List<Map<String, Object>>) ex.extensions().get("conflicts")).getFirst();
              assertThat(item)
                  .containsEntry("teacher_name", "Ana Lima")
                  .containsEntry("class_name", "1º Ano")
                  .containsEntry("time_slot_id", "t2")
                  .containsEntry("start_time", "08:20")
                  .containsEntry("end_time", "09:10");
            });
    assertThat(store.all()).hasSize(1);
  }

  @Test
  void anIdempotencyKeyReturnsTheSameSubstitutionAndRefusesAnotherBody() {
    Substitution first = create.create(AS_ANA, KEY, physics("t1"));

    assertThat(create.create(AS_ANA, KEY, physics("t1"))).isEqualTo(first);
    assertThat(store.all()).hasSize(1);
    assertProblem(
        () -> create.create(AS_ANA, KEY, physics("t2")),
        ProblemCode.IDEMPOTENCY_KEY_REUSED,
        null,
        null);
    assertProblem(
        () -> create.create(AS_ANA, "not-a-uuid", physics("t2")),
        ProblemCode.VALIDATION_ERROR,
        "Idempotency-Key",
        FieldErrorCode.INVALID_FORMAT);
  }

  @Test
  void aRetryAfterMidnightStillGetsTheSubstitutionItCreated() {
    Substitution first = create.create(AS_ANA, KEY, physics("t1"));
    CreateSubstitution later =
        new CreateSubstitution(
            store,
            academic,
            java.time.Clock.fixed(Instant.parse("2026-10-15T03:01:00Z"), CLOCK.getZone()));

    assertThat(later.create(AS_ANA, KEY, physics("t1"))).isEqualTo(first);
    assertProblem(
        () -> later.create(AS_ANA, null, physics("t1")),
        ProblemCode.DATE_IN_PAST,
        "substitution_date",
        FieldErrorCode.DATE_IN_PAST);
  }

  @Test
  void aLessonOfAnInactiveOfferingIsAnInactiveReference() {
    academic.add(PHYSICS_1.edit(Patch.of(false), ADMIN, Instant.parse("2026-10-02T12:00:00Z")));

    assertProblem(
        () -> create.create(AS_ANA, null, physics("t1")),
        ProblemCode.INACTIVE_REFERENCE,
        null,
        null);
  }
}
