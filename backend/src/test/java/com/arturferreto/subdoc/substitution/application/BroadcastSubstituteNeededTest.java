package com.arturferreto.subdoc.substitution.application;

import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.COURSE;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.FIRST_YEAR;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.PHYSICS;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.PHYSICS_1;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.PHYSICS_2;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.SECOND;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.SECOND_YEAR;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.lesson;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CLOCK;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.NOW;
import static org.assertj.core.api.Assertions.assertThat;

import com.arturferreto.subdoc.academic.application.InMemoryAcademicStore;
import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.notification.application.port.DeviceStore;
import com.arturferreto.subdoc.notification.domain.Notification;
import com.arturferreto.subdoc.notification.domain.NotificationType;
import com.arturferreto.subdoc.substitution.application.CreateSubstitution.NewSubstitution;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore.Member;
import com.arturferreto.subdoc.substitution.domain.LeaveRef;
import com.arturferreto.subdoc.substitution.domain.NeededTask;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class BroadcastSubstituteNeededTest {

  private static final String NEXT_WEDNESDAY = "2026-10-21";

  private static final String WEDNESDAY_AFTER = "2026-10-28";

  private static final Teacher ANA = teacher("ana", "Ana Lima", Role.TEACHER);
  private static final Teacher BIA = teacher("bia", "Bia Reis", Role.TEACHER);
  private static final Teacher CID = teacher("cid", "Cid Moura", Role.TEACHER);
  private static final Teacher EVA = teacher("eva", "Eva Antiga", Role.TEACHER);
  private static final Teacher FAB = teacher("fab", "Fab Saiu", Role.TEACHER);
  private static final Teacher DORA = teacher("dora", "Dora Diretora", Role.ADMIN);

  private static final CurrentUser AS_ANA = new CurrentUser(ANA.id(), Role.TEACHER, "ana@x");

  private final InMemoryAcademicStore academic = new InMemoryAcademicStore();
  private final InMemorySubstitutionStore store =
      new InMemorySubstitutionStore(academic::findTeacher);
  private final CreateSubstitution create = new CreateSubstitution(store, academic, CLOCK);
  private final Map<UserId, String> versions = new HashMap<>();
  private final BroadcastSubstituteNeeded broadcast =
      new BroadcastSubstituteNeeded(store, academic, new Devices(), CLOCK);

  private static Teacher teacher(String id, String name, Role role) {
    return new Teacher(new UserId(id), name, role, true, 1);
  }

  private final class Devices implements DeviceStore {
    @Override
    public void register(Device device, String platform, String appVersion, Instant now) {}

    @Override
    public void unregister(String installationId, UserId userId) {}

    @Override
    public Map<UserId, List<Device>> of(Collection<UserId> userIds) {
      Map<UserId, List<Device>> result = new HashMap<>();
      userIds.stream()
          .filter(versions::containsKey)
          .forEach(
              id -> result.put(id, List.of(new Device(id.value(), id, "token", versions.get(id)))));
      return result;
    }

    @Override
    public void removeStale(Device device) {}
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
    List.of(ANA, BIA, CID, EVA, FAB, DORA).forEach(academic::add);
    for (Teacher t : List.of(ANA, BIA, CID, EVA, FAB, DORA)) {
      store.name(t.id(), t.name());
      store.member(new Member(t.id(), t.name(), null, null, t.role(), 1));
      versions.put(t.id(), "1.1.0");
    }
    versions.put(EVA.id(), "1.0.0");
    academic.add(lesson("l1", ANA, PHYSICS_1, SECOND, "WEDNESDAY"));
    academic.add(lesson("l2", CID, PHYSICS_2, SECOND, "WEDNESDAY"));
  }

  private Substitution pending(String date) {
    return create.create(
        AS_ANA,
        null,
        new NewSubstitution(
            null,
            PHYSICS_1.id().value(),
            date,
            List.of("t2"),
            "Consulta",
            "ACTIVITY_APPLICATION",
            true,
            null,
            null));
  }

  private List<Notification> needed() {
    return store.notifications().stream()
        .filter(n -> n.type() == NotificationType.SUBSTITUTE_NEEDED)
        .toList();
  }

  @Test
  void onlyTheFreeTeacherOnTheNewAppGetsItAndOnlyOnce() {
    Substitution pending = pending(NEXT_WEDNESDAY);
    NeededTask task =
        new NeededTask(
            "t1",
            List.of(pending.id()),
            List.of(1L),
            null,
            Set.of(ANA.id(), FAB.id()),
            NOW.minusSeconds(120));
    store.save(task);

    broadcast.process(task);

    assertThat(needed())
        .singleElement()
        .satisfies(
            n -> {
              assertThat(n.userId()).isEqualTo(BIA.id());
              assertThat(n.id()).isEqualTo("sn_t1_bia");
              assertThat(n.title()).isEqualTo("Aula sem substituto no seu horário");
              assertThat(n.message()).startsWith("Ana Lima · Qua, 21/10 · ");
              assertThat(n.leaveId()).isNull();
            });
    assertThat(store.neededTasks()).isEmpty();

    store.save(task);
    assertThat(broadcast.resume()).isEqualTo(1);
    assertThat(needed()).hasSize(1);
    assertThat(store.neededTasks()).isEmpty();
  }

  @Test
  void nothingForALessonThatHasStartedOrIsNoLongerWaiting() {
    Substitution pending = pending(NEXT_WEDNESDAY);
    Substitution taken = pending(WEDNESDAY_AFTER);
    new AnswerSubstitution(store, academic, CLOCK)
        .volunteer(new CurrentUser(BIA.id(), Role.TEACHER, "bia@x"), taken.id().value(), 1);
    NeededTask task =
        new NeededTask("t2", List.of(taken.id()), List.of(1L), null, Set.of(ANA.id()), NOW);

    broadcast.process(task);
    new BroadcastSubstituteNeeded(
            store,
            academic,
            new Devices(),
            java.time.Clock.fixed(
                LocalDate.parse(NEXT_WEDNESDAY).atTime(8, 20).atZone(CLOCK.getZone()).toInstant(),
                CLOCK.getZone()))
        .process(
            new NeededTask("t3", List.of(pending.id()), List.of(1L), null, Set.of(ANA.id()), NOW));

    assertThat(needed()).isEmpty();
  }

  @Test
  void aLateTaskNeverAnnouncesALaterWaveWithItsOldExclusions() {
    Substitution pending = pending(NEXT_WEDNESDAY);
    CurrentUser asBia = new CurrentUser(BIA.id(), Role.TEACHER, "bia@x");
    AnswerSubstitution answer = new AnswerSubstitution(store, academic, CLOCK);
    answer.volunteer(asBia, pending.id().value(), 1);
    answer.withdraw(asBia, pending.id().value(), 2, "Imprevisto");

    broadcast.process(
        new NeededTask("t5", List.of(pending.id()), List.of(1L), null, Set.of(ANA.id()), NOW));

    assertThat(needed()).isEmpty();
  }

  @Test
  void whoIsFreeForTwoLessonsOfAnAbsenceGetsOneNotice() {
    LeaveRef leave =
        new LeaveRef("leave1", LocalDate.parse(NEXT_WEDNESDAY), LocalDate.parse(WEDNESDAY_AFTER));
    List<Substitution> lessons =
        List.of(pending(NEXT_WEDNESDAY), pending(WEDNESDAY_AFTER)).stream()
            .map(s -> s.inLeave(leave))
            .toList();
    store.inTransaction(
        tx -> {
          lessons.forEach(tx::save);
          return null;
        });
    NeededTask task =
        new NeededTask(
            "t4",
            lessons.stream().map(Substitution::id).toList(),
            lessons.stream().map(Substitution::version).toList(),
            "leave1",
            Set.of(ANA.id()),
            NOW);

    broadcast.process(task);

    assertThat(needed())
        .filteredOn(n -> n.userId().equals(BIA.id()))
        .singleElement()
        .satisfies(
            n -> {
              assertThat(n.title()).isEqualTo("2 aulas sem substituto em que você está livre");
              assertThat(n.message()).isEqualTo("Ana Lima · Afastamento de 21/10 a 28/10");
              assertThat(n.leaveId()).isEqualTo("leave1");
              assertThat(n.substitutionId()).isEqualTo(lessons.getFirst().id().value());
            });
  }
}
