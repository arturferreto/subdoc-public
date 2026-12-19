package com.arturferreto.subdoc.substitution.application;

import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.COURSE;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.FIRST;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.FIRST_YEAR;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.FOURTH;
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
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arturferreto.subdoc.academic.application.InMemoryAcademicStore;
import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.maintenance.domain.MaintenanceTask;
import com.arturferreto.subdoc.maintenance.domain.Selector;
import com.arturferreto.subdoc.maintenance.domain.Selector.Field;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.Patch;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import com.arturferreto.subdoc.substitution.application.CreateSubstitution.NewSubstitution;
import com.arturferreto.subdoc.substitution.application.CreateSubstitution.SwapInput;
import com.arturferreto.subdoc.substitution.application.ListSubstituteCandidates.Candidate;
import com.arturferreto.subdoc.substitution.application.ListSubstituteCandidates.CandidatesQuery;
import com.arturferreto.subdoc.substitution.application.UpdateSubstitution.SubstitutionPatch;
import com.arturferreto.subdoc.substitution.application.ValidateSubstitutionDraft.Draft;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore.Member;
import com.arturferreto.subdoc.substitution.domain.DependentRef;
import com.arturferreto.subdoc.substitution.domain.DependentSubstitutionException;
import com.arturferreto.subdoc.substitution.domain.LockEntry;
import com.arturferreto.subdoc.substitution.domain.Person;
import com.arturferreto.subdoc.substitution.domain.Review;
import com.arturferreto.subdoc.substitution.domain.ReviewReasonCode;
import com.arturferreto.subdoc.substitution.domain.ScheduleSide;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DependencyCommandsTest {

  private static final String NEXT_WEDNESDAY = "2026-10-21";
  private static final String NEXT_FRIDAY = "2026-10-23";

  private static final Teacher ANA = teacher("ana", "Ana Lima", Role.TEACHER);
  private static final Teacher BIA = teacher("bia", "Bia Reis", Role.TEACHER);
  private static final Teacher CID = teacher("cid", "Cid Moura", Role.TEACHER);
  private static final Teacher DORA = teacher("dora", "Dora Diretora", Role.ADMIN);

  private static final CurrentUser AS_ANA = new CurrentUser(ANA.id(), Role.TEACHER, "ana@x");
  private static final CurrentUser AS_BIA = new CurrentUser(BIA.id(), Role.TEACHER, "bia@x");
  private static final CurrentUser AS_CID = new CurrentUser(CID.id(), Role.TEACHER, "cid@x");

  private static final UserId SEED = new UserId("seed-admin");

  private final InMemoryAcademicStore academic = new InMemoryAcademicStore();
  private final InMemorySubstitutionStore store =
      new InMemorySubstitutionStore(academic::findTeacher);
  private final CreateSubstitution create = new CreateSubstitution(store, academic, CLOCK);
  private final AnswerSubstitution answer = new AnswerSubstitution(store, academic, CLOCK);
  private final CancelSubstitution cancel = new CancelSubstitution(store, CLOCK);
  private final UpdateSubstitution update = new UpdateSubstitution(store, academic, CLOCK);
  private final ValidateSubstitutionDraft validate =
      new ValidateSubstitutionDraft(store, academic, CLOCK);
  private final ListSubstituteCandidates candidates =
      new ListSubstituteCandidates(store, academic, CLOCK);
  private final ReviewSubstitutions review = new ReviewSubstitutions(store, academic, CLOCK);
  private final CascadeDeactivation cascade = new CascadeDeactivation(store, CLOCK);

  private static Teacher teacher(String id, String name, Role role) {
    return new Teacher(new UserId(id), name, role, true, role == Role.ADMIN ? 0 : 1);
  }

  @BeforeEach
  void seed() {
    academic.add(COURSE);
    academic.add(FIRST_YEAR);
    academic.add(SECOND_YEAR);
    academic.add(PHYSICS);
    academic.add(MATH);
    List.of(PHYSICS_1, MATH_1, PHYSICS_2).forEach(academic::add);
    List.of(FIRST, SECOND, THIRD, FOURTH).forEach(academic::add);
    for (Teacher t : List.of(ANA, BIA, CID, DORA)) {
      academic.add(t);
      store.member(
          new Member(
              t.id(), t.name(), t.id().value() + "@x", null, t.role(), t.activeScheduleCount()));
    }
    academic.add(lesson("l1", ANA, PHYSICS_1, SECOND, "WEDNESDAY"));
    academic.add(lesson("l2", BIA, MATH_1, FOURTH, "FRIDAY"));
    academic.add(lesson("l3", BIA, MATH_1, THIRD, "WEDNESDAY"));
    academic.add(lesson("l4", CID, PHYSICS_2, FOURTH, "FRIDAY"));
  }

  private Substitution swap() {
    return create.create(
        AS_ANA,
        null,
        new NewSubstitution(
            null,
            PHYSICS_1.id().value(),
            NEXT_WEDNESDAY,
            List.of("t2"),
            "Congresso",
            "CLASS_SWAP",
            null,
            null,
            new SwapInput("bia", MATH_1.id().value(), NEXT_FRIDAY, List.of("t4"))));
  }

  private Substitution confirmedSwap() {
    Substitution waiting = swap();
    return answer.accept(AS_BIA, waiting.id().value(), 1).substitution();
  }

  private Substitution cidCoveredByBia() {
    return create.create(AS_CID, null, activity(PHYSICS_2.id().value(), NEXT_FRIDAY, "t4", "bia"));
  }

  private static NewSubstitution activity(
      String offeringId, String date, String slot, String substituteId) {
    return new NewSubstitution(
        null,
        offeringId,
        date,
        List.of(slot),
        "Consulta médica",
        "ACTIVITY_APPLICATION",
        true,
        substituteId,
        null);
  }

  private Substitution stored(Substitution s) {
    return store.find(s.id()).orElseThrow();
  }

  private List<LockEntry> entries(String lockId, Substitution s) {
    return store.lock(lockId).map(lock -> lock.entries()).orElse(List.of()).stream()
        .filter(entry -> entry.substitutionId().equals(s.id()))
        .toList();
  }

  @Test
  void item4BiaCoversCidAtTheTimeTheConfirmedSwapFreedForHer() {
    Substitution waiting = swap();
    assertThatThrownBy(this::cidCoveredByBia)
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> assertThat(ex.code()).isEqualTo(ProblemCode.SCHEDULE_CONFLICT));
    Substitution s1 = answer.accept(AS_BIA, waiting.id().value(), 1).substitution();
    assertThat(
            candidates.list(
                AS_CID,
                new CandidatesQuery(
                    "SUBSTITUTE", null, PHYSICS_2.id().value(), NEXT_FRIDAY, List.of("t4"), null)))
        .filteredOn(candidate -> candidate.member().id().equals(BIA.id()))
        .singleElement()
        .extracting(Candidate::available)
        .isEqualTo(true);

    Substitution s2 = cidCoveredByBia();

    assertThat(s2.reliesOnIds()).containsExactly(s1.id());
    assertThat(entries("teacher_bia_" + NEXT_FRIDAY, s2))
        .extracting(LockEntry::reliesOnId)
        .containsExactly(s1.id());
    assertThat(stored(s1).dependents())
        .singleElement()
        .satisfies(
            ref -> {
              assertThat(ref.substitutionId()).isEqualTo(s2.id());
              assertThat(ref.teacherName()).isEqualTo(BIA.name());
              assertThat(ref.requesterName()).isEqualTo(CID.name());
              assertThat(ref.substituteName()).isEqualTo(BIA.name());
              assertThat(ref.status()).isEqualTo(SubstitutionStatus.WAITING_CONFIRMATION);
              assertThat(ref.date()).isEqualTo(LocalDate.parse(NEXT_FRIDAY));
              assertThat(ref.className()).isEqualTo(SECOND_YEAR.name());
              assertThat(ref.side()).isEqualTo(ScheduleSide.SWAP);
            });
    assertThat(stored(s1).version()).isEqualTo(s1.version());
    assertThat(
            review.process(
                MaintenanceTask.revalidation(
                    List.of(Selector.where(Field.PARTICIPANT, "bia")), DORA.id(), NOW)))
        .isZero();
  }

  @Test
  void p41aTheSwapIsNotUndoneWhileCidsSubstitutionDependsOnIt() {
    Substitution s1 = confirmedSwap();
    Substitution s2 = cidCoveredByBia();
    String id = s1.id().value();

    assertBlockedBy(s2, () -> cancel.cancel(AS_ANA, id, 2, "Mudou a agenda"));
    assertBlockedBy(s2, () -> answer.withdraw(AS_BIA, id, 2, "Imprevisto"));
    assertBlockedBy(
        s2,
        () ->
            update.update(
                AS_ANA,
                id,
                2,
                new SubstitutionPatch(
                    Patch.absent(),
                    Patch.absent(),
                    Patch.absent(),
                    Patch.absent(),
                    Patch.absent(),
                    Patch.absent(),
                    Patch.absent(),
                    Patch.of(null))));
    assertThat(
            validate
                .validate(
                    AS_ANA,
                    new Draft(id, null, null, "2026-10-28", null, null, Patch.absent(), null))
                .conflicts())
        .anySatisfy(
            item ->
                assertThat(item)
                    .containsEntry("code", "DEPENDENT_SUBSTITUTION")
                    .containsEntry("conflicting_substitution_id", s2.id().value()));
    assertThat(
            update
                .updateJustification(AS_ANA, id, 2, "Congresso em Porto Alegre", null)
                .substitution()
                .justification()
                .value())
        .isEqualTo("Congresso em Porto Alegre");
  }

  @Test
  void theDependencyEndsWithTheDependentAndTheSwapIsFreeAgain() {
    Substitution s1 = confirmedSwap();
    Substitution s2 = cidCoveredByBia();

    cancel.cancel(AS_CID, s2.id().value(), 1, "Consulta remarcada");

    assertThat(stored(s1).dependents()).isEmpty();
    assertThat(stored(s2).reliesOnIds()).isEmpty();
    assertThat(cancel.cancel(AS_ANA, s1.id().value(), 2, "Mudou a agenda").status())
        .isEqualTo(SubstitutionStatus.CANCELLED);
  }

  @Test
  void r3Arq03AStaleDependentIsPrunedInsteadOfBlocking() {
    Substitution s1 = confirmedSwap();
    DependentRef stale =
        new DependentRef(
            new SubstitutionId("gone"),
            BIA.id(),
            BIA.name(),
            CID.id(),
            CID.name(),
            BIA.id(),
            BIA.name(),
            LocalDate.parse(NEXT_FRIDAY),
            FOURTH.range(),
            SECOND_YEAR.name(),
            SubstitutionStatus.WAITING_CONFIRMATION,
            ScheduleSide.SWAP);
    store.inTransaction(
        tx -> {
          tx.save(stored(s1).withDependents(List.of(stale)));
          return null;
        });

    Substitution cancelled = cancel.cancel(AS_ANA, s1.id().value(), 2, "Mudou a agenda");

    assertThat(cancelled.status()).isEqualTo(SubstitutionStatus.CANCELLED);
    assertThat(stored(s1).dependents()).isEmpty();
  }

  @Test
  void item5BiaAsksForASubstituteForTheLessonSheReceived() {
    Substitution waiting = swap();
    assertThatThrownBy(
            () ->
                create.create(
                    AS_BIA, null, activity(MATH_1.id().value(), NEXT_WEDNESDAY, "t2", null)))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> assertThat(ex.code()).isEqualTo(ProblemCode.LESSON_NOT_IN_REQUESTER_SCHEDULE));
    Substitution s1 = answer.accept(AS_BIA, waiting.id().value(), 1).substitution();

    Substitution s2 =
        create.create(AS_BIA, null, activity(MATH_1.id().value(), NEXT_WEDNESDAY, "t2", null));

    assertThat(s2.reliesOnIds()).containsExactly(s1.id());
    assertThat(stored(s1).dependents())
        .extracting(DependentRef::teacherId, DependentRef::side)
        .containsExactly(org.assertj.core.groups.Tuple.tuple(BIA.id(), ScheduleSide.MAIN));
    Substitution s3 =
        create.create(AS_ANA, null, activity(PHYSICS_1.id().value(), NEXT_FRIDAY, "t4", null));
    assertThat(s3.reliesOnIds()).containsExactly(s1.id());
    assertThat(stored(s1).dependents()).hasSize(2);
  }

  @Test
  void p44AnasDeactivationUndoesTheSwapAndFlagsCidsSubstitution() {
    Substitution s1 = confirmedSwap();
    Substitution s2 = cidCoveredByBia();
    assertThat(cascade.impactOf(ANA.id()).dependentsFlagged()).isEqualTo(1);

    cascade.process(MaintenanceTask.cascade(ANA.id(), DORA.id(), NOW));

    assertThat(stored(s1).status()).isEqualTo(SubstitutionStatus.CANCELLED);
    assertThat(stored(s1).dependents()).isEmpty();
    Substitution lost = stored(s2);
    assertThat(lost.status()).isEqualTo(SubstitutionStatus.WAITING_CONFIRMATION);
    assertThat(lost.review())
        .isEqualTo(new Review(ReviewReasonCode.DEPENDENCY_LOST, ScheduleSide.MAIN, NOW));
    assertThat(lost.reliesOnIds()).isEmpty();
    assertThat(entries("teacher_bia_" + NEXT_FRIDAY, lost))
        .extracting(LockEntry::reliesOnId)
        .containsOnlyNulls();
  }

  @Test
  void p44ADependentThatAlreadyHappenedNeitherBlocksTheCascadeNorGetsTheBadge() {
    Substitution s1 = confirmedSwap();
    Substitution s2 = cidCoveredByBia();
    store.inTransaction(
        tx -> {
          tx.save(
              SubstitutionFixtures.inStatus(
                  stored(s2), SubstitutionStatus.COMPLETED, new Person(BIA.id(), BIA.name())));
          return null;
        });
    assertThat(cascade.impactOf(ANA.id()).dependentsFlagged()).isZero();

    cascade.process(MaintenanceTask.cascade(ANA.id(), DORA.id(), NOW));

    assertThat(stored(s1).status()).isEqualTo(SubstitutionStatus.CANCELLED);
    Substitution happened = stored(s2);
    assertThat(happened.status()).isEqualTo(SubstitutionStatus.COMPLETED);
    assertThat(happened.review()).isNull();
    assertThat(happened.reliesOnIds()).isEmpty();
    assertThat(entries("teacher_bia_" + NEXT_FRIDAY, happened))
        .extracting(LockEntry::reliesOnId)
        .containsOnlyNulls();
  }

  @Test
  void p44BiaLeavesCidsSubstitutionFirstSoNothingIsFlagged() {
    Substitution s1 = confirmedSwap();
    Substitution s2 = cidCoveredByBia();
    assertThat(cascade.impactOf(BIA.id()).dependentsFlagged()).isZero();

    cascade.process(MaintenanceTask.cascade(BIA.id(), DORA.id(), NOW));

    assertThat(stored(s2).status()).isEqualTo(SubstitutionStatus.PENDING_SUBSTITUTE);
    assertThat(stored(s2).review()).isNull();
    assertThat(stored(s1).status()).isEqualTo(SubstitutionStatus.PENDING_SUBSTITUTE);
    assertThat(stored(s1).dependents()).isEmpty();
  }

  private static void assertBlockedBy(Substitution dependent, ThrowingCallable command) {
    assertThatThrownBy(command)
        .isInstanceOfSatisfying(
            DependentSubstitutionException.class,
            ex -> {
              assertThat(ex.code()).isEqualTo(ProblemCode.DEPENDENT_SUBSTITUTION_EXISTS);
              assertThat(ex.dependents())
                  .extracting(DependentRef::substitutionId)
                  .containsExactly(dependent.id());
              @SuppressWarnings("unchecked")
              List<Map<String, Object>> items =
                  (List<Map<String, Object>>) ex.extensions().get("conflicts");
              assertThat(items).hasSize(1);
            });
  }
}
