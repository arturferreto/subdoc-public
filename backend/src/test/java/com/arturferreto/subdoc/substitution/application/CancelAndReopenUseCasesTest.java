package com.arturferreto.subdoc.substitution.application;

import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.COURSE;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.FIRST;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.FIRST_YEAR;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.PHYSICS;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.PHYSICS_1;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.SECOND;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.lesson;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CLOCK;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arturferreto.subdoc.academic.application.InMemoryAcademicStore;
import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.Patch;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import com.arturferreto.subdoc.substitution.application.CreateSubstitution.NewSubstitution;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore.Member;
import com.arturferreto.subdoc.substitution.domain.Conflict;
import com.arturferreto.subdoc.substitution.domain.ConflictCode;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionEventType;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CancelAndReopenUseCasesTest {

  private static final Teacher ANA =
      new Teacher(new UserId("ana"), "Ana Lima", Role.TEACHER, true, 2);
  private static final Teacher BIA =
      new Teacher(new UserId("bia"), "Bia Reis", Role.TEACHER, true, 0);
  private static final Teacher DIRECTOR =
      new Teacher(new UserId("dir"), "Dora Diretora", Role.ADMIN, true, 0);
  private static final CurrentUser AS_ANA = new CurrentUser(ANA.id(), Role.TEACHER, "ana@x");
  private static final CurrentUser AS_BIA = new CurrentUser(BIA.id(), Role.TEACHER, "bia@x");
  private static final CurrentUser AS_DIRECTOR =
      new CurrentUser(DIRECTOR.id(), Role.ADMIN, "dir@x");
  private static final UserId SEED = new UserId("seed-admin");

  private final InMemoryAcademicStore academic = new InMemoryAcademicStore();
  private final InMemorySubstitutionStore store =
      new InMemorySubstitutionStore(academic::findTeacher);
  private final CreateSubstitution create = new CreateSubstitution(store, academic, CLOCK);
  private final CancelSubstitution cancel = new CancelSubstitution(store, CLOCK);
  private final ReopenSubstitution reopen = new ReopenSubstitution(store, academic, CLOCK);

  private Substitution created;

  @BeforeEach
  void seed() {
    academic.add(COURSE);
    academic.add(FIRST_YEAR);
    academic.add(PHYSICS);
    academic.add(PHYSICS_1);
    List.of(FIRST, SECOND).forEach(academic::add);
    List.of(ANA, BIA, DIRECTOR).forEach(academic::add);
    academic.add(lesson("l1", ANA, PHYSICS_1, FIRST, "WEDNESDAY"));
    academic.add(lesson("l2", ANA, PHYSICS_1, SECOND, "WEDNESDAY"));
    List.of(ANA, BIA, DIRECTOR).forEach(t -> store.name(t.id(), t.name()));
    store.member(new Member(DIRECTOR.id(), DIRECTOR.name(), null, null, Role.ADMIN, 0));
    created = create.create(AS_ANA, null, physics());
  }

  private static NewSubstitution physics() {
    return new NewSubstitution(
        null,
        PHYSICS_1.id().value(),
        "2026-10-14",
        List.of("t1", "t2"),
        "Consulta médica",
        "ACTIVITY_APPLICATION",
        true,
        null,
        null);
  }

  private static void assertCode(ThrowingCallable call, ProblemCode code) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(DomainException.class, ex -> assertThat(ex.code()).isEqualTo(code));
  }

  private String id() {
    return created.id().value();
  }

  @Test
  void theRequesterCancelsWithAReasonAndTheLocksAreReleased() {
    Substitution cancelled = cancel.cancel(AS_ANA, id(), 1, "Consulta remarcada");

    assertThat(cancelled.status()).isEqualTo(SubstitutionStatus.CANCELLED);
    assertThat(cancelled.cancellation().by().name()).isEqualTo("Ana Lima");
    assertThat(cancelled.cancellation().reason()).isEqualTo("Consulta remarcada");
    assertThat(store.find(created.id())).contains(cancelled);
    assertThat(store.lock("teacher_ana_2026-10-14").orElseThrow().entries()).isEmpty();
    assertThat(store.lock("class_k1_2026-10-14").orElseThrow().entries()).isEmpty();
    assertThat(store.events())
        .extracting(e -> e.type())
        .containsExactly(SubstitutionEventType.CREATED, SubstitutionEventType.CANCELLED);
    assertThat(store.lastNotified()).containsExactly("dir SUBSTITUTION_CANCELLED");
  }

  @Test
  void anAdminCancelsAndAnotherTeacherCannot() {
    assertCode(() -> cancel.cancel(AS_BIA, id(), 1, "x"), ProblemCode.FORBIDDEN);
    assertThat(cancel.cancel(AS_DIRECTOR, id(), 1, "x").cancellation().by().id())
        .isEqualTo(DIRECTOR.id());
    assertThat(store.lastNotified()).containsExactly("ana SUBSTITUTION_CANCELLED");
  }

  @Test
  void ifMatchProtectsTheCommandsAndARetryAfterASuccessGetsTheResult() {
    assertCode(() -> cancel.cancel(AS_ANA, id(), 7, "x"), ProblemCode.VERSION_MISMATCH);
    Substitution cancelled = cancel.cancel(AS_ANA, id(), 1, "x");

    assertThat(cancel.cancel(AS_ANA, id(), 1, "x")).isEqualTo(cancelled);
    assertCode(() -> cancel.cancel(AS_DIRECTOR, id(), 1, "x"), ProblemCode.VERSION_MISMATCH);
    assertCode(() -> cancel.cancel(AS_ANA, id(), 2, "x"), ProblemCode.INVALID_STATUS_TRANSITION);
    assertCode(() -> cancel.cancel(AS_ANA, "missing", 1, "x"), ProblemCode.NOT_FOUND);
  }

  @Test
  void theRequesterReopensIntoPendingSubstituteWithTheLocksBack() {
    cancel.cancel(AS_ANA, id(), 1, "x");

    Substitution reopened = reopen.reopen(AS_ANA, id(), 2).substitution();

    assertThat(reopened.status()).isEqualTo(SubstitutionStatus.PENDING_SUBSTITUTE);
    assertThat(reopened.cancellation()).isNull();
    assertThat(reopened.reopening().by().id()).isEqualTo(ANA.id());
    assertThat(reopened.version()).isEqualTo(3);
    assertThat(store.lock("teacher_ana_2026-10-14").orElseThrow().entries()).hasSize(2);
    assertThat(store.events().getLast().type()).isEqualTo(SubstitutionEventType.REOPENED);
    assertThat(reopen.reopen(AS_ANA, id(), 2).substitution()).isEqualTo(reopened);
  }

  @Test
  void anAdminReopensAndAnotherTeacherCannot() {
    cancel.cancel(AS_ANA, id(), 1, "x");

    assertCode(() -> reopen.reopen(AS_BIA, id(), 2), ProblemCode.FORBIDDEN);
    assertThat(reopen.reopen(AS_DIRECTOR, id(), 2).substitution().reopening().by().id())
        .isEqualTo(DIRECTOR.id());
  }

  @Test
  void onlyACancelledOneIsReopened() {
    assertCode(() -> reopen.reopen(AS_ANA, id(), 1), ProblemCode.INVALID_STATUS_TRANSITION);
  }

  @Test
  void aDateNowInThePastCannotBeReopened() {
    cancel.cancel(AS_ANA, id(), 1, "x");
    ReopenSubstitution tomorrow =
        new ReopenSubstitution(
            store, academic, Clock.fixed(Instant.parse("2026-10-15T13:00:00Z"), CLOCK.getZone()));

    assertCode(() -> tomorrow.reopen(AS_ANA, id(), 2), ProblemCode.DATE_IN_PAST);
  }

  @Test
  void aLessonNoLongerInTheTimetableOrAnInactiveRecordBlocksTheReopening() {
    cancel.cancel(AS_ANA, id(), 1, "x");
    academic.add(PHYSICS_1.edit(Patch.of(false), SEED, Instant.parse("2026-10-14T12:00:00Z")));

    assertCode(() -> reopen.reopen(AS_ANA, id(), 2), ProblemCode.INACTIVE_REFERENCE);
  }

  @Test
  void aConflictThatAppearedMeanwhileBlocksTheReopening() {
    cancel.cancel(AS_ANA, id(), 1, "x");
    Substitution again = create.create(AS_ANA, null, physics());

    assertThatThrownBy(() -> reopen.reopen(AS_ANA, id(), 2))
        .isInstanceOfSatisfying(
            ScheduleConflictException.class,
            ex ->
                assertThat(ex.conflicts())
                    .extracting(Conflict::code, Conflict::conflictingSubstitutionId)
                    .containsOnly(
                        org.assertj.core.groups.Tuple.tuple(
                            ConflictCode.DUPLICATE_SUBSTITUTION, again.id())));
    assertThat(store.find(created.id()).orElseThrow().status())
        .isEqualTo(SubstitutionStatus.CANCELLED);
  }
}
