package com.arturferreto.subdoc.substitution.application;

import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.COURSE;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.FIRST_YEAR;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.PHYSICS;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.PHYSICS_1;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.SECOND;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.lesson;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CLOCK;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.NOW;
import static org.assertj.core.api.Assertions.assertThat;

import com.arturferreto.subdoc.academic.application.InMemoryAcademicStore;
import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.maintenance.domain.MaintenanceTask;
import com.arturferreto.subdoc.substitution.application.CascadeDeactivation.Impact;
import com.arturferreto.subdoc.substitution.application.CreateSubstitution.NewSubstitution;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionTransaction;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionEventType;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CascadeDeactivationTest {

  private static final String TODAY = "2026-10-14";

  private static final String NEXT_WEEK = "2026-10-21";

  private static final Teacher ANA = teacher("ana", "Ana Lima", Role.TEACHER);
  private static final Teacher BIA = teacher("bia", "Bia Reis", Role.TEACHER);
  private static final Teacher DORA = teacher("dora", "Dora Diretora", Role.ADMIN);
  private static final CurrentUser AS_ANA = new CurrentUser(ANA.id(), Role.TEACHER, "ana@x");

  private final InMemoryAcademicStore academic = new InMemoryAcademicStore();

  private final AtomicInteger failures = new AtomicInteger();

  private final InMemorySubstitutionStore store =
      new InMemorySubstitutionStore(academic::findTeacher) {
        @Override
        public <T> T inTransaction(Function<SubstitutionTransaction, T> work) {
          if (failures.getAndUpdate(left -> Math.max(0, left - 1)) > 0) {
            throw new IllegalStateException("test: Firestore unavailable");
          }
          return super.inTransaction(work);
        }
      };
  private final CreateSubstitution create = new CreateSubstitution(store, academic, CLOCK);
  private final CascadeDeactivation cascade = new CascadeDeactivation(store, CLOCK);

  private static Teacher teacher(String id, String name, Role role) {
    return new Teacher(new UserId(id), name, role, true, 1);
  }

  @BeforeEach
  void seed() {
    academic.add(COURSE);
    academic.add(FIRST_YEAR);
    academic.add(PHYSICS);
    academic.add(PHYSICS_1);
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

  private Substitution reloaded(Substitution s) {
    return store.find(s.id()).orElseThrow();
  }

  @Test
  void theImpactCountsWhatWillChangeAndWhatHasAlreadyStarted() {
    anaWithBia(TODAY);
    anaWithBia(NEXT_WEEK);

    assertThat(cascade.impactOf(ANA.id())).isEqualTo(new Impact(1, 1, 0, 0, 0));
    assertThat(cascade.impactOf(BIA.id())).isEqualTo(new Impact(0, 0, 1, 1, 0));
  }

  @Test
  void row26TheRequestersCancelledFromNowOnAndTheStartedOneStays() {
    Substitution started = anaWithBia(TODAY);
    Substitution future = anaWithBia(NEXT_WEEK);
    MaintenanceTask task = MaintenanceTask.cascade(ANA.id(), DORA.id(), NOW);

    cascade.process(task);

    Substitution cancelled = reloaded(future);
    assertThat(cancelled.status()).isEqualTo(SubstitutionStatus.CANCELLED);
    assertThat(cancelled.cancellation().by()).isNull();
    assertThat(cancelled.updatedById()).isEqualTo(DORA.id());
    assertThat(store.lock("teacher_ana_" + NEXT_WEEK).orElseThrow().entries()).isEmpty();
    assertThat(store.lock("teacher_bia_" + NEXT_WEEK).orElseThrow().entries()).isEmpty();
    assertThat(reloaded(started)).isEqualTo(started);
    assertThat(store.events().getLast().type()).isEqualTo(SubstitutionEventType.CANCELLED);
    assertThat(store.tasks()).containsExactly(task.done(0));
  }

  @Test
  void oneSubstitutionThatFailsDoesNotHoldBackTheOthersAndTheTaskStaysPending() {
    Substitution first = anaWithBia(NEXT_WEEK);
    Substitution second = anaWithBia("2026-10-28");
    failures.set(1);

    cascade.process(MaintenanceTask.cascade(ANA.id(), DORA.id(), NOW));

    assertThat(List.of(reloaded(first), reloaded(second)))
        .filteredOn(s -> s.status() == SubstitutionStatus.CANCELLED)
        .hasSize(1);
    assertThat(store.tasks()).isEmpty();
  }

  @Test
  void row27TheSubstituteLeavesFromNowOnAndARerunChangesNothing() {
    Substitution started = anaWithBia(TODAY);
    Substitution future = anaWithBia(NEXT_WEEK);
    MaintenanceTask task = MaintenanceTask.cascade(BIA.id(), DORA.id(), NOW);

    cascade.process(task);
    int events = store.events().size();
    cascade.process(task);

    Substitution left = reloaded(future);
    assertThat(left.status()).isEqualTo(SubstitutionStatus.PENDING_SUBSTITUTE);
    assertThat(left.substitute()).isNull();
    assertThat(store.lock("teacher_bia_" + NEXT_WEEK).orElseThrow().entries()).isEmpty();
    assertThat(store.lock("teacher_ana_" + NEXT_WEEK).orElseThrow().entries()).hasSize(1);
    assertThat(reloaded(started)).isEqualTo(started);
    assertThat(store.events()).hasSize(events);
    assertThat(store.lastNotified()).containsExactly("ana SUBSTITUTE_REMOVED");
  }
}
