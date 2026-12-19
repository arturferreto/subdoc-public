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
import com.arturferreto.subdoc.substitution.application.UpdateSubstitution.SubstitutionPatch;
import com.arturferreto.subdoc.substitution.application.UpdateSubstitution.Updated;
import com.arturferreto.subdoc.substitution.domain.LockEntry;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionEventType;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class UpdateSubstitutionTest {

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

  private final InMemoryAcademicStore academic = new InMemoryAcademicStore();
  private final InMemorySubstitutionStore store =
      new InMemorySubstitutionStore(academic::findTeacher);
  private final CreateSubstitution create = new CreateSubstitution(store, academic, CLOCK);
  private final UpdateSubstitution update = new UpdateSubstitution(store, academic, CLOCK);

  private Substitution created;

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
    academic.add(lesson("l5", ANA, PHYSICS_1, FIRST, "THURSDAY"));
    academic.add(lesson("l3", BIA, MATH_1, THIRD, "WEDNESDAY"));
    List.of(ANA, BIA, DIRECTOR).forEach(t -> store.name(t.id(), t.name()));
    created = create.create(AS_ANA, null, newPhysics("2026-10-14", "t1"));
  }

  private static NewSubstitution newPhysics(String date, String... slots) {
    return new NewSubstitution(
        null,
        PHYSICS_1.id().value(),
        date,
        List.of(slots),
        "Consulta médica",
        "ACTIVITY_APPLICATION",
        true,
        null,
        null);
  }

  private static SubstitutionPatch patch(
      Patch<String> date, Patch<List<String>> slots, Patch<String> justification) {
    return new SubstitutionPatch(
        Patch.absent(),
        date,
        slots,
        justification,
        Patch.of(true),
        Patch.absent(),
        Patch.absent(),
        Patch.absent());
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

  private String id() {
    return created.id().value();
  }

  @Test
  void moreTimeSlotsMoveTheLocksAndKeepPendingSubstitute() {
    Updated updated =
        update.update(
            AS_ANA, id(), 1, patch(Patch.absent(), Patch.of(List.of("t1", "t4")), Patch.absent()));

    assertThat(updated.requiresReconfirmation()).isFalse();
    assertThat(updated.substitution().timeSlots())
        .extracting(slot -> slot.timeSlotId().value())
        .containsExactly("t1", "t4");
    assertThat(updated.substitution().version()).isEqualTo(2);
    assertThat(store.lock("teacher_ana_2026-10-14").orElseThrow().entries())
        .extracting(entry -> entry.timeSlotId().value())
        .containsExactlyInAnyOrder("t1", "t4");
    assertThat(store.events().getLast().type()).isEqualTo(SubstitutionEventType.UPDATED);
  }

  @Test
  void movingTheDateReleasesTheOldDayAndHoldsTheNewOne() {
    Updated updated =
        update.update(
            AS_ANA, id(), 1, patch(Patch.of("2026-10-15"), Patch.absent(), Patch.absent()));

    assertThat(updated.substitution().date()).hasToString("2026-10-15");
    assertThat(store.lock("teacher_ana_2026-10-14").orElseThrow().entries()).isEmpty();
    assertThat(store.lock("class_k1_2026-10-14").orElseThrow().entries()).isEmpty();
    assertThat(store.lock("teacher_ana_2026-10-15").orElseThrow().entries())
        .extracting(LockEntry::substitutionId)
        .containsExactly(created.id());
  }

  @Test
  void aNewDateIsNotInThePastAndMustBeAlessonOfTheRequester() {
    assertProblem(
        () ->
            update.update(
                AS_ANA, id(), 1, patch(Patch.of("2026-10-07"), Patch.absent(), Patch.absent())),
        ProblemCode.DATE_IN_PAST,
        "substitution_date",
        FieldErrorCode.DATE_IN_PAST);
    assertProblem(
        () ->
            update.update(
                AS_ANA, id(), 1, patch(Patch.of("2026-10-16"), Patch.absent(), Patch.absent())),
        ProblemCode.LESSON_NOT_IN_REQUESTER_SCHEDULE,
        "subject_offering_id",
        FieldErrorCode.LESSON_NOT_IN_REQUESTER_SCHEDULE);
    assertProblem(
        () ->
            update.update(
                AS_ANA, id(), 1, patch(Patch.absent(), Patch.of(List.of("t3")), Patch.absent())),
        ProblemCode.LESSON_NOT_IN_REQUESTER_SCHEDULE,
        "time_slot_ids",
        FieldErrorCode.LESSON_NOT_IN_REQUESTER_SCHEDULE);
  }

  @Test
  void anotherFieldOfASubstitutionAlreadyInThePastCanStillBeEdited() {
    UpdateSubstitution tomorrow =
        new UpdateSubstitution(
            store, academic, Clock.fixed(Instant.parse("2026-10-15T13:00:00Z"), CLOCK.getZone()));

    Updated updated =
        tomorrow.update(AS_ANA, id(), 1, patch(Patch.absent(), Patch.absent(), Patch.of("Exame")));

    assertThat(updated.substitution().justification().value()).isEqualTo("Exame");
    assertThat(updated.substitution().date()).hasToString("2026-10-14");
  }

  @Test
  void onlyTheRequesterChangesTheJustification() {
    assertProblem(
        () ->
            update.update(
                AS_DIRECTOR, id(), 1, patch(Patch.absent(), Patch.absent(), Patch.of("x"))),
        ProblemCode.JUSTIFICATION_OWNER_ONLY,
        null,
        null);
    assertProblem(
        () -> update.updateJustification(AS_DIRECTOR, id(), 1, "x", true),
        ProblemCode.JUSTIFICATION_OWNER_ONLY,
        null,
        null);
    assertProblem(
        () -> update.update(AS_BIA, id(), 1, patch(Patch.absent(), Patch.absent(), Patch.of("x"))),
        ProblemCode.FORBIDDEN,
        null,
        null);

    Updated updated = update.updateJustification(AS_ANA, id(), 1, "  Exame de rotina ", true);

    assertThat(updated.substitution().justification().value()).isEqualTo("Exame de rotina");
    assertThat(store.events())
        .extracting(e -> e.type())
        .endsWith(SubstitutionEventType.UPDATED, SubstitutionEventType.JUSTIFICATION_UPDATED);
  }

  @Test
  void savingWithoutChangesWritesNothingOnBothRoutes() {
    int events = store.events().size();

    Updated patched =
        update.update(
            AS_DIRECTOR,
            id(),
            1,
            patch(Patch.of("2026-10-14"), Patch.of(List.of("t1")), Patch.of("Consulta médica")));
    Updated put = update.updateJustification(AS_ANA, id(), 1, " Consulta médica ", true);

    for (Updated updated : List.of(patched, put)) {
      assertThat(updated.substitution()).isEqualTo(created);
      assertThat(updated.requiresReconfirmation()).isFalse();
    }
    assertThat(store.find(created.id()).orElseThrow().version()).isEqualTo(1);
    assertThat(store.find(created.id()).orElseThrow().activityDeclaredById()).isEqualTo(ANA.id());
    assertThat(store.events()).hasSize(events);
    assertProblem(
        () -> update.updateJustification(AS_ANA, id(), 1, "Consulta médica", false),
        ProblemCode.VALIDATION_ERROR,
        "has_activity_declaration",
        FieldErrorCode.ACTIVITY_DECLARATION_REQUIRED);
  }

  @Test
  void anAdminEditsTheLessonOfSomeoneElse() {
    Updated updated =
        update.update(
            AS_DIRECTOR, id(), 1, patch(Patch.absent(), Patch.of(List.of("t2")), Patch.absent()));

    assertThat(updated.substitution().updatedById()).isEqualTo(DIRECTOR.id());
    assertThat(updated.substitution().activityDeclaredById()).isEqualTo(DIRECTOR.id());
  }

  @Test
  void theDeclarationIsReconfirmedOnEveryEdit() {
    SubstitutionPatch undeclared =
        new SubstitutionPatch(
            Patch.absent(),
            Patch.absent(),
            Patch.absent(),
            Patch.of("x"),
            Patch.absent(),
            Patch.absent(),
            Patch.absent(),
            Patch.absent());

    assertProblem(
        () -> update.update(AS_ANA, id(), 1, undeclared),
        ProblemCode.VALIDATION_ERROR,
        "has_activity_declaration",
        FieldErrorCode.ACTIVITY_DECLARATION_REQUIRED);
    assertProblem(
        () -> update.updateJustification(AS_ANA, id(), 1, "x", null),
        ProblemCode.VALIDATION_ERROR,
        "has_activity_declaration",
        FieldErrorCode.ACTIVITY_DECLARATION_REQUIRED);
  }

  @Test
  void row9BecomingASwapNeedsItsSwapSide() {
    SubstitutionPatch withoutSide =
        new SubstitutionPatch(
            Patch.absent(),
            Patch.absent(),
            Patch.absent(),
            Patch.absent(),
            Patch.of(true),
            Patch.of("CLASS_SWAP"),
            Patch.absent(),
            Patch.absent());

    assertThatThrownBy(() -> update.update(AS_ANA, id(), 1, withoutSide))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex ->
                assertThat(ex.violations())
                    .extracting(FieldViolation::field, FieldViolation::code)
                    .containsExactly(
                        org.assertj.core.groups.Tuple.tuple(
                            "class_swap", FieldErrorCode.REQUIRED)));
  }

  @Test
  void anEditIntoAnotherSubstitutionsTimeConflicts() {
    Substitution other = create.create(AS_ANA, null, newPhysics("2026-10-14", "t2"));

    assertThatThrownBy(
            () ->
                update.update(
                    AS_ANA,
                    id(),
                    1,
                    patch(Patch.absent(), Patch.of(List.of("t1", "t2")), Patch.absent())))
        .isInstanceOfSatisfying(
            ScheduleConflictException.class,
            ex ->
                assertThat(ex.conflicts())
                    .extracting(c -> c.conflictingSubstitutionId())
                    .containsOnly(other.id()));
    assertThat(store.find(created.id()).orElseThrow().version()).isEqualTo(1);
  }

  @Test
  void aStaleVersionOrACancelledOneIsRefused() {
    assertProblem(
        () -> update.update(AS_ANA, id(), 9, patch(Patch.absent(), Patch.absent(), Patch.of("x"))),
        ProblemCode.VERSION_MISMATCH,
        null,
        null);
    new CancelSubstitution(store, CLOCK).cancel(AS_ANA, id(), 1, "x");
    assertProblem(
        () -> update.update(AS_ANA, id(), 2, patch(Patch.absent(), Patch.absent(), Patch.of("y"))),
        ProblemCode.INVALID_STATUS_TRANSITION,
        null,
        null);
    assertProblem(
        () -> update.updateJustification(AS_ANA, id(), 2, "y", true),
        ProblemCode.INVALID_STATUS_TRANSITION,
        null,
        null);
  }
}
