package com.arturferreto.subdoc.substitution.application;

import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.COURSE;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.FIRST_YEAR;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.PHYSICS;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.PHYSICS_1;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.PHYSICS_2;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.SECOND;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.SECOND_YEAR;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.lesson;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CHEMISTRY_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CLOCK;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M1;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MARIA;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MARIA_ON_FRIDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.NOW;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.inStatus;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.swap;
import static org.assertj.core.api.Assertions.assertThat;

import com.arturferreto.subdoc.academic.application.InMemoryAcademicStore;
import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.maintenance.domain.MaintenanceTask;
import com.arturferreto.subdoc.maintenance.domain.Selector;
import com.arturferreto.subdoc.maintenance.domain.Selector.Field;
import com.arturferreto.subdoc.substitution.application.CreateSubstitution.NewSubstitution;
import com.arturferreto.subdoc.substitution.domain.DependentRef;
import com.arturferreto.subdoc.substitution.domain.ReviewReasonCode;
import com.arturferreto.subdoc.substitution.domain.ScheduleSide;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionEvent;
import com.arturferreto.subdoc.substitution.domain.SubstitutionEventType;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SubstitutionTickTest {

  private static final String WEDNESDAY = "2026-10-14";

  private static final String NEXT_WEDNESDAY = "2026-10-21";

  private static final Teacher ANA = teacher("ana", "Ana Lima", Role.TEACHER);
  private static final Teacher BIA = teacher("bia", "Bia Reis", Role.TEACHER);
  private static final Teacher DORA = teacher("dora", "Dora Diretora", Role.ADMIN);
  private static final CurrentUser AS_ANA = new CurrentUser(ANA.id(), Role.TEACHER, "ana@x");
  private static final CurrentUser AS_BIA = new CurrentUser(BIA.id(), Role.TEACHER, "bia@x");

  private final InMemoryAcademicStore academic = new InMemoryAcademicStore();
  private final InMemorySubstitutionStore store =
      new InMemorySubstitutionStore(academic::findTeacher);
  private final CreateSubstitution create = new CreateSubstitution(store, academic, CLOCK);
  private final AnswerSubstitution answer = new AnswerSubstitution(store, academic, CLOCK);
  private final ReviewSubstitutions review = new ReviewSubstitutions(store, academic, CLOCK);
  private final CascadeDeactivation cascade = new CascadeDeactivation(store, CLOCK);
  private final SubstitutionTick tick = new SubstitutionTick(store, review, cascade, CLOCK);

  private static Teacher teacher(String id, String name, Role role) {
    return new Teacher(new UserId(id), name, role, true, 1);
  }

  @BeforeEach
  void seed() {
    academic.add(COURSE);
    academic.add(FIRST_YEAR);
    academic.add(SECOND_YEAR);
    academic.add(PHYSICS);
    academic.add(PHYSICS_1);
    academic.add(PHYSICS_2);
    academic.add(SECOND);
    List.of(ANA, BIA, DORA).forEach(academic::add);
    List.of(ANA, BIA, DORA).forEach(t -> store.name(t.id(), t.name()));
    academic.add(lesson("l1", ANA, PHYSICS_1, SECOND, "WEDNESDAY"));
  }

  private Substitution anaWithBia(String date) {
    return create.create(
        AS_ANA,
        null,
        new NewSubstitution(
            null,
            PHYSICS_1.id().value(),
            date,
            List.of(SECOND.id().value()),
            "Consulta",
            "ACTIVITY_APPLICATION",
            true,
            BIA.id().value(),
            null));
  }

  private Substitution confirmed(String date) {
    Substitution waiting = anaWithBia(date);
    return answer.accept(AS_BIA, waiting.id().value(), 1).substitution();
  }

  private Substitution reloaded(Substitution s) {
    return store.find(s.id()).orElseThrow();
  }

  private void put(Substitution s) {
    store.inTransaction(
        tx -> {
          tx.save(s);
          return null;
        });
  }

  @Test
  void row20TheTickCompletesWhatIsOverAndNothingElse() {
    Substitution over = confirmed(WEDNESDAY);
    Substitution ahead = confirmed(NEXT_WEDNESDAY);
    int dispatched = store.dispatched().size();

    assertThat(tick.run().completed()).isEqualTo(1);

    Substitution completed = reloaded(over);
    assertThat(completed.status()).isEqualTo(SubstitutionStatus.COMPLETED);
    assertThat(completed.version()).isEqualTo(over.version() + 1);
    assertThat(reloaded(ahead)).isEqualTo(ahead);
    SubstitutionEvent event = store.events().getLast();
    assertThat(event.type()).isEqualTo(SubstitutionEventType.COMPLETED);
    assertThat(event.userId()).isNull();
    assertThat(store.dispatched()).hasSize(dispatched);
    int events = store.events().size();
    assertThat(tick.run().completed()).isZero();
    assertThat(store.events()).hasSize(events);
  }

  @Test
  void row23AWaitingOneIsNotCompletedButALateAcceptanceIsByTheNextTick() {
    Substitution waiting = anaWithBia(WEDNESDAY);

    assertThat(tick.run().completed()).isZero();
    assertThat(reloaded(waiting).status()).isEqualTo(SubstitutionStatus.WAITING_CONFIRMATION);

    answer.accept(AS_BIA, waiting.id().value(), 1);
    assertThat(tick.run().completed()).isEqualTo(1);
    assertThat(reloaded(waiting).status()).isEqualTo(SubstitutionStatus.COMPLETED);
  }

  @Test
  void m71TheBadgeDoesNotStopTheCompletionAndLeavesWithIt() {
    Substitution over = confirmed(WEDNESDAY);
    put(over.flagged(ReviewReasonCode.SUBSTITUTE_SCHEDULE_CONFLICT, NOW));

    tick.run();

    assertThat(reloaded(over).status()).isEqualTo(SubstitutionStatus.COMPLETED);
    assertThat(reloaded(over).review()).isNull();
    assertThat(store.events())
        .extracting(SubstitutionEvent::type)
        .endsWith(SubstitutionEventType.COMPLETED, SubstitutionEventType.REVIEW_RESOLVED);
    assertThat(store.events().getLast().userId()).isNull();
  }

  @Test
  void c13TheSwapsIndexShowsTheCompletedDependentAndItsVersionStays() {
    Substitution dependent = confirmed(WEDNESDAY);
    Substitution swap =
        inStatus(
            swap("s1", CHEMISTRY_2, LocalDate.parse(WEDNESDAY), MARIA_ON_FRIDAY, M1),
            SubstitutionStatus.CONFIRMED,
            MARIA);
    DependentRef ref =
        new DependentRef(
            dependent.id(),
            ANA.id(),
            ANA.name(),
            ANA.id(),
            ANA.name(),
            BIA.id(),
            BIA.name(),
            dependent.date(),
            dependent.range(),
            dependent.lesson().className(),
            SubstitutionStatus.CONFIRMED,
            ScheduleSide.MAIN);
    put(swap.withDependents(List.of(ref)));
    put(dependent.withReliance(List.of(swap.id())));

    tick.run();

    Substitution after = store.find(swap.id()).orElseThrow();
    assertThat(after.status()).isEqualTo(SubstitutionStatus.CONFIRMED);
    assertThat(after.version()).isEqualTo(swap.version());
    assertThat(after.dependents())
        .singleElement()
        .satisfies(r -> assertThat(r.status()).isEqualTo(SubstitutionStatus.COMPLETED));
  }

  @Test
  void aTaskARequestLeftPendingIsResumedOnceItsRequestHadItsTime() {
    Substitution ahead = anaWithBia(NEXT_WEDNESDAY);
    academic.add(lesson("l2", BIA, PHYSICS_2, SECOND, "WEDNESDAY"));
    Selector bia = Selector.where(Field.PARTICIPANT, BIA.id().value());
    MaintenanceTask interrupted =
        MaintenanceTask.revalidation(List.of(bia), DORA.id(), NOW.minus(Duration.ofMinutes(5)));
    MaintenanceTask running = MaintenanceTask.revalidation(List.of(bia), DORA.id(), NOW);
    store.save(interrupted);
    store.save(running);

    SubstitutionTick.Result result = tick.run();

    assertThat(result.tasksDone()).isEqualTo(1);
    assertThat(result.reviewFlagged()).isEqualTo(1);
    assertThat(reloaded(ahead).review().reason())
        .isEqualTo(ReviewReasonCode.SUBSTITUTE_REGULAR_CLASS_CONFLICT);
    assertThat(store.findPendingTasks(Instant.MAX, 10)).containsExactly(running);
  }

  @Test
  void theSweepDropsADependentThatNoLongerDependsAndKeepsTheVersion() {
    Substitution swap =
        inStatus(
            swap("s1", CHEMISTRY_2, LocalDate.parse(WEDNESDAY), MARIA_ON_FRIDAY, M1),
            SubstitutionStatus.CONFIRMED,
            MARIA);
    DependentRef orphan =
        new DependentRef(
            new SubstitutionId("gone"),
            ANA.id(),
            ANA.name(),
            ANA.id(),
            ANA.name(),
            null,
            null,
            LocalDate.parse(WEDNESDAY),
            swap.range(),
            swap.lesson().className(),
            SubstitutionStatus.CANCELLED,
            ScheduleSide.MAIN);
    put(swap.withDependents(List.of(orphan)));

    tick.run();

    Substitution swept = store.find(swap.id()).orElseThrow();
    assertThat(swept.dependents()).isEmpty();
    assertThat(swept.version()).isEqualTo(swap.version());
  }
}
