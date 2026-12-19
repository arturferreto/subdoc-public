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

import com.arturferreto.subdoc.academic.application.InMemoryAcademicStore;
import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.maintenance.domain.MaintenanceTask;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.Patch;
import com.arturferreto.subdoc.substitution.application.CreateSubstitution.NewSubstitution;
import com.arturferreto.subdoc.substitution.application.CreateSubstitution.SwapInput;
import com.arturferreto.subdoc.substitution.application.UpdateSubstitution.SubstitutionPatch;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore.Member;
import com.arturferreto.subdoc.substitution.domain.DependentRef;
import com.arturferreto.subdoc.substitution.domain.LockEntry;
import com.arturferreto.subdoc.substitution.domain.ScheduleLock;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import com.arturferreto.subdoc.substitution.domain.SubstitutionType;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.function.Predicate;
import org.junit.jupiter.api.Test;

class DependencyInvariantTest {

  private static final String NEXT_WEDNESDAY = "2026-10-21";
  private static final String NEXT_FRIDAY = "2026-10-23";
  private static final int STEPS = 300;

  private static final Teacher ANA = teacher("ana", "Ana Lima");
  private static final Teacher BIA = teacher("bia", "Bia Reis");
  private static final Teacher CID = teacher("cid", "Cid Moura");
  private static final Teacher EDU = teacher("edu", "Edu Costa");
  private static final Teacher DORA =
      new Teacher(new UserId("dora"), "Dora Diretora", Role.ADMIN, true, 0);
  private static final UserId SEED = new UserId("seed-admin");

  private InMemoryAcademicStore academic;
  private InMemorySubstitutionStore store;
  private CreateSubstitution create;
  private AnswerSubstitution answer;
  private CancelSubstitution cancel;
  private ReopenSubstitution reopen;
  private UpdateSubstitution update;
  private CascadeDeactivation cascade;
  private Random random;

  private static Teacher teacher(String id, String name) {
    return new Teacher(new UserId(id), name, Role.TEACHER, true, 1);
  }

  private static CurrentUser as(Teacher teacher) {
    return new CurrentUser(teacher.id(), teacher.role(), teacher.id().value() + "@x");
  }

  @Test
  void theIndexMatchesTheEntriesAfterEveryCommand() {
    for (long seed : List.of(20261015L, 41L, 7L, 1234567L, 99L)) {
      world(seed);
      boolean dependents = false;
      for (int step = 0; step < STEPS; step++) {
        String command = step(random.nextInt(13));
        assertInvariant("seed " + seed + ", step " + step + " (" + command + ")");
        dependents |= store.all().stream().anyMatch(s -> !s.dependents().isEmpty());
      }
      assertThat(dependents).as("seed " + seed + " reached a dependency").isTrue();
    }
  }

  private void world(long seed) {
    random = new Random(seed);
    academic = new InMemoryAcademicStore();
    store = new InMemorySubstitutionStore(academic::findTeacher);
    create = new CreateSubstitution(store, academic, CLOCK);
    answer = new AnswerSubstitution(store, academic, CLOCK);
    cancel = new CancelSubstitution(store, CLOCK);
    reopen = new ReopenSubstitution(store, academic, CLOCK);
    update = new UpdateSubstitution(store, academic, CLOCK);
    cascade = new CascadeDeactivation(store, CLOCK);
    academic.add(COURSE);
    academic.add(FIRST_YEAR);
    academic.add(SECOND_YEAR);
    academic.add(PHYSICS);
    academic.add(MATH);
    List.of(PHYSICS_1, MATH_1, PHYSICS_2).forEach(academic::add);
    List.of(FIRST, SECOND, THIRD, FOURTH).forEach(academic::add);
    for (Teacher t : List.of(ANA, BIA, CID, EDU, DORA)) {
      academic.add(t);
      store.member(
          new Member(
              t.id(), t.name(), t.id().value() + "@x", null, t.role(), t.activeScheduleCount()));
    }
    academic.add(lesson("l1", ANA, PHYSICS_1, SECOND, "WEDNESDAY"));
    academic.add(lesson("l2", BIA, MATH_1, FOURTH, "FRIDAY"));
    academic.add(lesson("l3", BIA, MATH_1, THIRD, "WEDNESDAY"));
    academic.add(lesson("l4", CID, PHYSICS_2, FOURTH, "FRIDAY"));
    academic.add(lesson("l5", EDU, PHYSICS_2, FIRST, "MONDAY"));
  }

  private String step(int command) {
    try {
      switch (command) {
        case 0 -> create.create(as(ANA), null, anasSwap());
        case 1 -> on(s -> s.status() == SubstitutionStatus.WAITING_CONFIRMATION, this::accept);
        case 2 -> create.create(as(CID), null, cids(random.nextBoolean() ? "bia" : "edu"));
        case 3 -> create.create(as(BIA), null, received(MATH_1.id().value(), NEXT_WEDNESDAY, "t2"));
        case 4 -> create.create(as(ANA), null, received(PHYSICS_1.id().value(), NEXT_FRIDAY, "t4"));
        case 5 ->
            on(
                s -> s.status() != SubstitutionStatus.CANCELLED,
                s -> cancel.cancel(requester(s), s.id().value(), s.version(), "Mudou a agenda"));
        case 6 ->
            on(
                s -> s.status() == SubstitutionStatus.CONFIRMED,
                s ->
                    answer.withdraw(
                        substitute(s), s.id().value(), s.version(), "Imprevisto na família"));
        case 7 ->
            on(
                s -> s.status() == SubstitutionStatus.WAITING_CONFIRMATION,
                s -> answer.decline(substitute(s), s.id().value(), s.version(), "Tenho banca"));
        case 8 ->
            on(
                s -> s.substitute() != null,
                s -> update.removeSubstitute(requester(s), s.id().value(), s.version()));
        case 9 ->
            on(
                s -> s.requester().id().equals(CID.id()) && s.isOpen(),
                s ->
                    update.changeSubstitute(
                        as(CID),
                        s.id().value(),
                        s.version(),
                        random.nextBoolean() ? "bia" : "edu",
                        true));
        case 10 ->
            on(
                s -> s.status() == SubstitutionStatus.CANCELLED,
                s -> reopen.reopen(requester(s), s.id().value(), s.version()));
        case 11 ->
            on(
                s -> s.type() == SubstitutionType.CLASS_SWAP && s.isOpen(),
                s ->
                    update.update(
                        requester(s),
                        s.id().value(),
                        s.version(),
                        new SubstitutionPatch(
                            Patch.absent(),
                            Patch.absent(),
                            Patch.absent(),
                            Patch.absent(),
                            Patch.absent(),
                            Patch.absent(),
                            Patch.absent(),
                            Patch.of(
                                new SwapInput(
                                    "bia",
                                    MATH_1.id().value(),
                                    random.nextBoolean() ? NEXT_FRIDAY : "2026-10-30",
                                    List.of("t4"))))));
        default -> {
          if (random.nextInt(4) == 0) {
            Teacher gone = List.of(ANA, BIA, CID).get(random.nextInt(3));
            cascade.process(MaintenanceTask.cascade(gone.id(), DORA.id(), NOW));
          }
        }
      }
    } catch (DomainException refused) {
      return command + " refused: " + refused.code();
    }
    return String.valueOf(command);
  }

  private void accept(Substitution s) {
    answer.accept(substitute(s), s.id().value(), s.version());
  }

  private void on(
      Predicate<Substitution> which, java.util.function.Consumer<Substitution> command) {
    List<Substitution> matching =
        store.all().stream()
            .filter(which)
            .sorted(java.util.Comparator.comparing(s -> s.id().value()))
            .toList();
    if (!matching.isEmpty()) {
      command.accept(matching.get(random.nextInt(matching.size())));
    }
  }

  private static CurrentUser requester(Substitution s) {
    return new CurrentUser(s.requester().id(), Role.TEACHER, s.requester().id().value() + "@x");
  }

  private static CurrentUser substitute(Substitution s) {
    return new CurrentUser(s.substitute().id(), Role.TEACHER, s.substitute().id().value() + "@x");
  }

  private static NewSubstitution anasSwap() {
    return new NewSubstitution(
        null,
        PHYSICS_1.id().value(),
        NEXT_WEDNESDAY,
        List.of("t2"),
        "Congresso",
        "CLASS_SWAP",
        null,
        null,
        new SwapInput("bia", MATH_1.id().value(), NEXT_FRIDAY, List.of("t4")));
  }

  private static NewSubstitution cids(String substituteId) {
    return new NewSubstitution(
        null,
        PHYSICS_2.id().value(),
        NEXT_FRIDAY,
        List.of("t4"),
        "Consulta médica",
        "ACTIVITY_APPLICATION",
        true,
        substituteId,
        null);
  }

  private static NewSubstitution received(String offeringId, String date, String slot) {
    return new NewSubstitution(
        null,
        offeringId,
        date,
        List.of(slot),
        "Banca de TCC",
        "ACTIVITY_APPLICATION",
        true,
        null,
        null);
  }

  private void assertInvariant(String where) {
    Map<SubstitutionId, Substitution> all = new HashMap<>();
    store.all().forEach(s -> all.put(s.id(), s));
    Map<SubstitutionId, Set<SubstitutionId>> fromEntries = new HashMap<>();
    for (ScheduleLock lock : store.locks()) {
      for (LockEntry entry : lock.entries()) {
        if (entry.reliesOnId() != null) {
          fromEntries
              .computeIfAbsent(entry.substitutionId(), id -> new HashSet<>())
              .add(entry.reliesOnId());
        }
      }
    }
    for (Substitution s : all.values()) {
      assertThat(new HashSet<>(s.reliesOnIds()))
          .as(where + ": relies_on_ids of " + s.id())
          .isEqualTo(fromEntries.getOrDefault(s.id(), Set.of()));
      for (SubstitutionId swapId : s.reliesOnIds()) {
        Substitution swap = all.get(swapId);
        assertThat(swap).as(where + ": " + swapId + " exists").isNotNull();
        assertThat(swap.dependents())
            .as(where + ": " + swapId + " lists " + s.id())
            .extracting(DependentRef::substitutionId)
            .contains(s.id());
      }
      for (DependentRef ref : s.dependents()) {
        Substitution dependent = all.get(ref.substitutionId());
        assertThat(dependent).as(where + ": dependent " + ref.substitutionId()).isNotNull();
        assertThat(dependent.status()).isNotEqualTo(SubstitutionStatus.CANCELLED);
        assertThat(dependent.reliesOnIds())
            .as(where + ": " + ref.substitutionId() + " relies on " + s.id())
            .contains(s.id());
      }
      if (!s.dependents().isEmpty()) {
        assertThat(s.status())
            .as(where + ": status of " + s.id())
            .isIn(SubstitutionStatus.CONFIRMED, SubstitutionStatus.COMPLETED);
        List<ScheduleLock> held = new ArrayList<>();
        for (String lockId : s.lockIds()) {
          store.lock(lockId).ifPresent(held::add);
        }
        assertThat(held.stream().flatMap(lock -> lock.entries().stream()))
            .as(where + ": entries of " + s.id())
            .filteredOn(entry -> entry.substitutionId().equals(s.id()))
            .hasSameSizeAs(s.lockEntries());
      }
    }
  }
}
