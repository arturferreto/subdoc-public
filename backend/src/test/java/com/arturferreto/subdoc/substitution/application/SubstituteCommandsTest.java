package com.arturferreto.subdoc.substitution.application;

import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.COURSE;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.FIRST_YEAR;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.MATH;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.MATH_1;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.PHYSICS;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.PHYSICS_1;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.PHYSICS_2;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.SECOND;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.SECOND_YEAR;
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
import com.arturferreto.subdoc.substitution.application.ReopenSubstitution.Reopened;
import com.arturferreto.subdoc.substitution.application.UpdateSubstitution.SubstitutionPatch;
import com.arturferreto.subdoc.substitution.application.UpdateSubstitution.Updated;
import com.arturferreto.subdoc.substitution.domain.Conflict;
import com.arturferreto.subdoc.substitution.domain.ConflictCode;
import com.arturferreto.subdoc.substitution.domain.LockEntry;
import com.arturferreto.subdoc.substitution.domain.LockRole;
import com.arturferreto.subdoc.substitution.domain.Person;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionEventType;
import com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SubstituteCommandsTest {

  private static final String WEDNESDAY = "2026-10-14";

  private static final Teacher ANA = teacher("ana", "Ana Lima", Role.TEACHER);
  private static final Teacher BIA = teacher("bia", "Bia Reis", Role.TEACHER);
  private static final Teacher CID = teacher("cid", "Cid Moura", Role.TEACHER);
  private static final Teacher DORA = teacher("dora", "Dora Diretora", Role.ADMIN);

  private static final CurrentUser AS_ANA = new CurrentUser(ANA.id(), Role.TEACHER, "ana@x");
  private static final CurrentUser AS_DORA = new CurrentUser(DORA.id(), Role.ADMIN, "dora@x");

  private final InMemoryAcademicStore academic = new InMemoryAcademicStore();

  private final Map<UserId, Teacher> usersInTransaction = new HashMap<>();

  private final InMemorySubstitutionStore store =
      new InMemorySubstitutionStore(
          id ->
              usersInTransaction.containsKey(id)
                  ? Optional.of(usersInTransaction.get(id))
                  : academic.findTeacher(id));
  private final CreateSubstitution create = new CreateSubstitution(store, academic, CLOCK);
  private final UpdateSubstitution update = new UpdateSubstitution(store, academic, CLOCK);
  private final CancelSubstitution cancel = new CancelSubstitution(store, CLOCK);
  private final ReopenSubstitution reopen = new ReopenSubstitution(store, academic, CLOCK);

  private static Teacher teacher(String id, String name, Role role) {
    return new Teacher(new UserId(id), name, role, true, 1);
  }

  @BeforeEach
  void seed() {
    academic.add(COURSE);
    academic.add(FIRST_YEAR);
    academic.add(SECOND_YEAR);
    academic.add(PHYSICS);
    academic.add(MATH);
    academic.add(PHYSICS_1);
    academic.add(MATH_1);
    academic.add(PHYSICS_2);
    academic.add(SECOND);
    academic.add(THIRD);
    List.of(ANA, BIA, CID, DORA).forEach(academic::add);
    List.of(ANA, BIA, CID, DORA).forEach(t -> store.name(t.id(), t.name()));
    academic.add(lesson("l1", ANA, PHYSICS_1, SECOND, "WEDNESDAY"));
    academic.add(lesson("l2", CID, MATH_1, THIRD, "WEDNESDAY"));
    academic.add(lesson("l3", CID, MATH_1, SECOND, "TUESDAY"));
  }

  private static NewSubstitution physics(String substituteId) {
    return new NewSubstitution(
        null,
        PHYSICS_1.id().value(),
        WEDNESDAY,
        List.of("t2"),
        "Consulta",
        "ACTIVITY_APPLICATION",
        true,
        substituteId,
        null);
  }

  private static void assertCode(ThrowingCallable call, ProblemCode code) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(DomainException.class, ex -> assertThat(ex.code()).isEqualTo(code));
  }

  private List<LockEntry> lockOf(Teacher teacher) {
    return store.lock("teacher_" + teacher.id().value() + "_" + WEDNESDAY).orElseThrow().entries();
  }

  @Test
  void row2CreatedWithAFreeSubstituteHoldsTheirTimeAndLetsThemReadTheJustification() {
    Substitution created = create.create(AS_ANA, null, physics(BIA.id().value()));

    assertThat(created.status()).isEqualTo(SubstitutionStatus.WAITING_CONFIRMATION);
    assertThat(created.readerIds()).containsExactly(ANA.id(), BIA.id());
    assertThat(lockOf(BIA))
        .extracting(LockEntry::role, LockEntry::confirmed)
        .containsExactly(tuple(LockRole.SUBSTITUTE, false));
  }

  @Test
  void aBusyIneligibleOrSelfSubstituteIsRefused() {
    Teacher eli = teacher("eli", "Eli Neto", Role.TEACHER);
    academic.add(eli);
    academic.add(lesson("l9", eli, PHYSICS_2, SECOND, "WEDNESDAY"));
    create.create(
        new CurrentUser(eli.id(), Role.TEACHER, "eli@x"),
        null,
        new NewSubstitution(
            null,
            PHYSICS_2.id().value(),
            WEDNESDAY,
            List.of("t2"),
            "x",
            "ACTIVITY_APPLICATION",
            true,
            BIA.id().value(),
            null));

    assertThatThrownBy(() -> create.create(AS_ANA, null, physics(BIA.id().value())))
        .isInstanceOfSatisfying(
            ScheduleConflictException.class,
            ex ->
                assertThat(ex.conflicts())
                    .extracting(Conflict::code)
                    .containsExactly(ConflictCode.SUBSTITUTE_SCHEDULE_CONFLICT));
    assertThatThrownBy(() -> create.create(AS_ANA, null, physics(ANA.id().value())))
        .isInstanceOfSatisfying(
            ScheduleConflictException.class,
            ex ->
                assertThat(ex.conflicts())
                    .extracting(Conflict::code)
                    .containsExactly(ConflictCode.REQUESTER_IS_SUBSTITUTE));
    assertThatThrownBy(() -> create.create(AS_ANA, null, physics(DORA.id().value())))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex ->
                assertThat(ex.violations())
                    .extracting(FieldViolation::field, FieldViolation::code)
                    .containsExactly(
                        tuple("substitute_teacher_id", FieldErrorCode.SUBSTITUTE_NOT_ELIGIBLE)));
  }

  @Test
  void aRegularLessonOfTheSubstituteConflicts() {
    academic.add(lesson("l4", CID, MATH_1, SECOND, "WEDNESDAY"));

    assertThatThrownBy(() -> create.create(AS_ANA, null, physics(CID.id().value())))
        .isInstanceOfSatisfying(
            ScheduleConflictException.class,
            ex ->
                assertThat(ex.conflicts())
                    .extracting(Conflict::code)
                    .containsExactly(ConflictCode.SUBSTITUTE_REGULAR_CLASS_CONFLICT));
  }

  @Test
  void row3And4SettingAndChangingTheSubstituteMovesTheirLocks() {
    Substitution created = create.create(AS_ANA, null, physics(null));
    String id = created.id().value();

    Updated set = update.changeSubstitute(AS_ANA, id, 1, BIA.id().value(), true);
    Updated changed = update.changeSubstitute(AS_DORA, id, 2, CID.id().value(), true);

    assertThat(set.substitution().status()).isEqualTo(SubstitutionStatus.WAITING_CONFIRMATION);
    assertThat(changed.substitution().substitute().id()).isEqualTo(CID.id());
    assertThat(lockOf(BIA)).isEmpty();
    assertThat(lockOf(CID)).extracting(LockEntry::role).containsExactly(LockRole.SUBSTITUTE);
    assertThat(changed.substitution().readerIds()).containsExactly(ANA.id(), CID.id());
    assertThat(store.events())
        .extracting(e -> e.type())
        .containsExactly(
            SubstitutionEventType.CREATED,
            SubstitutionEventType.SUBSTITUTE_CHANGED,
            SubstitutionEventType.SUBSTITUTE_CHANGED);
    assertThat(store.lastNotified())
        .containsExactly(
            "cid SUBSTITUTE_REQUESTED", "bia SUBSTITUTE_REMOVED", "ana SUBSTITUTION_UPDATED");
  }

  @Test
  void row5RemovingTheSubstituteReleasesThemWithoutTheDeclaration() {
    Substitution created = create.create(AS_ANA, null, physics(BIA.id().value()));

    Updated removed = update.removeSubstitute(AS_ANA, created.id().value(), 1);

    assertThat(removed.substitution().status()).isEqualTo(SubstitutionStatus.PENDING_SUBSTITUTE);
    assertThat(lockOf(BIA)).isEmpty();
    assertThat(lockOf(ANA)).hasSize(1);
    assertCode(
        () -> update.changeSubstitute(AS_ANA, created.id().value(), 2, null, true),
        ProblemCode.VALIDATION_ERROR);
  }

  @Test
  void row10APatchChangesTheTimeSlotsAndTheSubstituteTogether() {
    academic.add(lesson("l5", ANA, PHYSICS_1, THIRD, "WEDNESDAY"));
    Substitution created = create.create(AS_ANA, null, physics(BIA.id().value()));

    SubstitutionPatch both =
        new SubstitutionPatch(
            Patch.absent(),
            Patch.absent(),
            Patch.of(List.of("t2", "t3")),
            Patch.absent(),
            Patch.of(true),
            Patch.absent(),
            Patch.of(CID.id().value()),
            Patch.absent());
    assertThatThrownBy(() -> update.update(AS_ANA, created.id().value(), 1, both))
        .isInstanceOf(ScheduleConflictException.class);
    assertThat(lockOf(BIA)).hasSize(1);

    SubstitutionPatch withBia =
        new SubstitutionPatch(
            Patch.absent(),
            Patch.absent(),
            Patch.of(List.of("t2", "t3")),
            Patch.absent(),
            Patch.of(true),
            Patch.absent(),
            Patch.of(BIA.id().value()),
            Patch.absent());
    Updated updated = update.update(AS_ANA, created.id().value(), 1, withBia);
    assertThat(lockOf(BIA)).hasSize(2);
    assertThat(updated.substitution().timeSlots()).hasSize(2);
  }

  @Test
  void row19AnAdminChangesTheSubstituteOfACompletedOneBackToWaiting() {
    Substitution created = create.create(AS_ANA, null, physics(null));
    Substitution completed =
        SubstitutionFixtures.inStatus(
            created, SubstitutionStatus.COMPLETED, new Person(BIA.id(), BIA.name()));
    store.inTransaction(
        tx -> {
          tx.save(completed);
          return null;
        });

    assertCode(
        () ->
            update.changeSubstitute(
                AS_ANA, created.id().value(), completed.version(), CID.id().value(), true),
        ProblemCode.SUBSTITUTION_COMPLETED);
    Updated updated =
        update.changeSubstitute(
            AS_DORA, created.id().value(), completed.version(), CID.id().value(), true);
    assertThat(updated.substitution().status()).isEqualTo(SubstitutionStatus.WAITING_CONFIRMATION);
    assertThat(updated.requiresReconfirmation()).isTrue();
  }

  @Test
  void afterCompletedTheRequesterNeitherEditsNorCancelsButAnAdminDoes() {
    Substitution created = create.create(AS_ANA, null, physics(BIA.id().value()));
    Substitution completed =
        SubstitutionFixtures.inStatus(
            created, SubstitutionStatus.COMPLETED, new Person(BIA.id(), BIA.name()));
    store.inTransaction(
        tx -> {
          tx.save(completed);
          return null;
        });
    String id = created.id().value();
    SubstitutionPatch anotherDate =
        new SubstitutionPatch(
            Patch.absent(),
            Patch.of("2026-10-21"),
            Patch.absent(),
            Patch.absent(),
            Patch.of(true),
            Patch.absent(),
            Patch.absent(),
            Patch.absent());

    assertCode(
        () -> update.update(AS_ANA, id, completed.version(), anotherDate),
        ProblemCode.SUBSTITUTION_COMPLETED);
    assertCode(
        () -> cancel.cancel(AS_ANA, id, completed.version(), "Mudou a agenda"),
        ProblemCode.SUBSTITUTION_COMPLETED);
    assertThat(cancel.cancel(AS_DORA, id, completed.version(), "Registro em duplicidade").status())
        .isEqualTo(SubstitutionStatus.CANCELLED);
  }

  @Test
  void row21ReopeningKeepsAFreeSubstituteAndDropsABusyOne() {
    Substitution first = create.create(AS_ANA, null, physics(BIA.id().value()));
    cancel.cancel(AS_ANA, first.id().value(), 1, "x");

    Reopened kept = reopen.reopen(AS_ANA, first.id().value(), 2);

    assertThat(kept.substituteDropped()).isFalse();
    assertThat(kept.substitution().status()).isEqualTo(SubstitutionStatus.WAITING_CONFIRMATION);
    assertThat(lockOf(BIA)).hasSize(1);

    cancel.cancel(AS_ANA, first.id().value(), 3, "y");
    Teacher eli = teacher("eli", "Eli Neto", Role.TEACHER);
    academic.add(eli);
    academic.add(lesson("l9", eli, PHYSICS_2, SECOND, "WEDNESDAY"));
    create.create(
        new CurrentUser(eli.id(), Role.TEACHER, "eli@x"),
        null,
        new NewSubstitution(
            null,
            PHYSICS_2.id().value(),
            WEDNESDAY,
            List.of("t2"),
            "x",
            "ACTIVITY_APPLICATION",
            true,
            BIA.id().value(),
            null));

    Reopened dropped = reopen.reopen(AS_ANA, first.id().value(), 4);

    assertThat(dropped.substituteDropped()).isTrue();
    assertThat(dropped.substitution().status()).isEqualTo(SubstitutionStatus.PENDING_SUBSTITUTE);
    assertThat(dropped.substitution().substitute()).isNull();
    assertThat(dropped.substitution().readerIds()).containsExactly(ANA.id());
  }

  @Test
  void theSameIdempotencyKeyWithAnotherSubstituteIsAReusedKey() {
    String key = "6f1c8f0e-8a1e-4b7e-9d0f-2f8a1c3b4d5e";
    create.create(AS_ANA, key, physics(BIA.id().value()));

    assertCode(
        () -> create.create(AS_ANA, key, physics(CID.id().value())),
        ProblemCode.IDEMPOTENCY_KEY_REUSED);
    assertThat(create.create(AS_ANA, key, physics(BIA.id().value())).substitute().id())
        .isEqualTo(BIA.id());
  }

  @Test
  void movingTheDateChecksTheKeptSubstituteAgain() {
    Teacher edu = new Teacher(new UserId("edu"), "Edu Admin", Role.ADMIN, true, 1);
    academic.add(edu);
    store.name(edu.id(), edu.name());
    academic.add(lesson("l7", edu, MATH_1, THIRD, "MONDAY", "2026-10-01", "2026-10-16"));
    academic.add(lesson("l8", ANA, PHYSICS_1, SECOND, "WEDNESDAY"));
    Substitution created = create.create(AS_ANA, null, physics(edu.id().value()));
    SubstitutionPatch nextWeek =
        new SubstitutionPatch(
            Patch.absent(),
            Patch.of("2026-10-21"),
            Patch.absent(),
            Patch.absent(),
            Patch.of(true),
            Patch.absent(),
            Patch.absent(),
            Patch.absent());

    assertThatThrownBy(() -> update.update(AS_ANA, created.id().value(), 1, nextWeek))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> assertThat(ex.code()).isEqualTo(ProblemCode.SUBSTITUTE_NOT_ELIGIBLE));

    Substitution withBia =
        create.create(
            new CurrentUser(CID.id(), Role.TEACHER, "cid@x"),
            null,
            new NewSubstitution(
                null,
                MATH_1.id().value(),
                "2026-10-20",
                List.of("t2"),
                "x",
                "ACTIVITY_APPLICATION",
                true,
                BIA.id().value(),
                null));
    usersInTransaction.put(BIA.id(), new Teacher(BIA.id(), BIA.name(), Role.TEACHER, false, 1));
    SubstitutionPatch nextTuesday =
        new SubstitutionPatch(
            Patch.absent(),
            Patch.of("2026-10-27"),
            Patch.absent(),
            Patch.absent(),
            Patch.of(true),
            Patch.absent(),
            Patch.absent(),
            Patch.absent());
    assertThatThrownBy(
            () ->
                update.update(
                    new CurrentUser(CID.id(), Role.TEACHER, "cid@x"),
                    withBia.id().value(),
                    1,
                    nextTuesday))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> assertThat(ex.code()).isEqualTo(ProblemCode.SUBSTITUTE_NOT_ELIGIBLE));
  }

  @Test
  void aSubstituteDeactivatedWhileTheCommandRunsIsRefusedInsideTheTransaction() {
    usersInTransaction.put(BIA.id(), new Teacher(BIA.id(), BIA.name(), Role.TEACHER, false, 1));

    assertThatThrownBy(() -> create.create(AS_ANA, null, physics(BIA.id().value())))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> assertThat(ex.code()).isEqualTo(ProblemCode.SUBSTITUTE_NOT_ELIGIBLE));
    assertThat(store.all()).isEmpty();
  }
}
