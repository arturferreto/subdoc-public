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
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arturferreto.subdoc.academic.application.InMemoryAcademicStore;
import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.notification.domain.Notification;
import com.arturferreto.subdoc.notification.domain.NotificationType;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import com.arturferreto.subdoc.substitution.application.AnswerSubstitution.Answered;
import com.arturferreto.subdoc.substitution.application.CreateSubstitution.NewSubstitution;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore.Member;
import com.arturferreto.subdoc.substitution.domain.LockEntry;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionEventType;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class VolunteerCommandsTest {

  private static final String NEXT_WEDNESDAY = "2026-10-21";

  private static final Teacher ANA = teacher("ana", "Ana Lima", Role.TEACHER);
  private static final Teacher BIA = teacher("bia", "Bia Reis", Role.TEACHER);
  private static final Teacher CID = teacher("cid", "Cid Moura", Role.TEACHER);
  private static final Teacher DORA = teacher("dora", "Dora Diretora", Role.ADMIN);

  private static final CurrentUser AS_ANA = new CurrentUser(ANA.id(), Role.TEACHER, "ana@x");
  private static final CurrentUser AS_BIA = new CurrentUser(BIA.id(), Role.TEACHER, "bia@x");
  private static final CurrentUser AS_CID = new CurrentUser(CID.id(), Role.TEACHER, "cid@x");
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
  private final AnswerSubstitution answer = new AnswerSubstitution(store, academic, CLOCK);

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
    List.of(ANA, BIA, CID, DORA).forEach(academic::add);
    List.of(ANA, BIA, CID, DORA).forEach(t -> store.name(t.id(), t.name()));
    store.member(new Member(DORA.id(), DORA.name(), null, null, Role.ADMIN, 0));
    academic.add(lesson("l1", ANA, PHYSICS_1, SECOND, "WEDNESDAY"));
    academic.add(lesson("l2", CID, PHYSICS_2, SECOND, "WEDNESDAY"));
  }

  private Substitution pending() {
    return create.create(
        AS_ANA,
        null,
        new NewSubstitution(
            null,
            PHYSICS_1.id().value(),
            NEXT_WEDNESDAY,
            List.of("t2"),
            "Consulta",
            "ACTIVITY_APPLICATION",
            true,
            null,
            null));
  }

  private static void assertCode(ThrowingCallable call, ProblemCode code) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(DomainException.class, ex -> assertThat(ex.code()).isEqualTo(code));
  }

  @Test
  void aFreeTeacherTakesItConfirmedAndTheRequesterAndTheAdminsAreTold() {
    Substitution pending = pending();
    int before = store.notifications().size();

    Answered taken = answer.volunteer(AS_BIA, pending.id().value(), 1);

    assertThat(taken.substitution().status()).isEqualTo(SubstitutionStatus.CONFIRMED);
    assertThat(taken.substitution().substitute().id()).isEqualTo(BIA.id());
    assertThat(taken.actedOnBehalf()).isFalse();
    assertThat(store.lock("teacher_bia_" + NEXT_WEDNESDAY).orElseThrow().entries())
        .isNotEmpty()
        .allMatch(LockEntry::confirmed);
    assertThat(store.events().getLast().type())
        .isEqualTo(SubstitutionEventType.SUBSTITUTE_VOLUNTEERED);
    assertThat(store.notifications().subList(before, store.notifications().size()))
        .extracting(Notification::userId, Notification::type)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple(ANA.id(), NotificationType.SUBSTITUTE_VOLUNTEERED),
            org.assertj.core.groups.Tuple.tuple(
                DORA.id(), NotificationType.SUBSTITUTE_VOLUNTEERED));
    assertThat(answer.volunteer(AS_BIA, pending.id().value(), 1).substitution().version())
        .isEqualTo(2);
  }

  @Test
  void whoComesSecondGetsTheVersionConflict() {
    Substitution pending = pending();
    answer.volunteer(AS_BIA, pending.id().value(), 1);

    assertCode(
        () -> answer.volunteer(AS_DORA, pending.id().value(), 1), ProblemCode.VERSION_MISMATCH);
    assertCode(
        () -> answer.volunteer(AS_DORA, pending.id().value(), 2),
        ProblemCode.INVALID_STATUS_TRANSITION);
  }

  @Test
  void theRequesterAnAdminWithoutLessonsAndAnInactiveUserAreNotEligible() {
    Substitution pending = pending();

    assertCode(
        () -> answer.volunteer(AS_ANA, pending.id().value(), 1),
        ProblemCode.SUBSTITUTE_NOT_ELIGIBLE);
    assertCode(
        () -> answer.volunteer(AS_DORA, pending.id().value(), 1),
        ProblemCode.SUBSTITUTE_NOT_ELIGIBLE);
    usersInTransaction.put(BIA.id(), new Teacher(BIA.id(), BIA.name(), Role.TEACHER, false, 1));
    assertCode(
        () -> answer.volunteer(AS_BIA, pending.id().value(), 1),
        ProblemCode.SUBSTITUTE_NOT_ELIGIBLE);
    assertThat(store.find(pending.id()).orElseThrow().version()).isEqualTo(1);
  }

  @Test
  void whoTeachesAtThatTimeGetsTheScheduleConflict() {
    Substitution pending = pending();

    assertCode(
        () -> answer.volunteer(AS_CID, pending.id().value(), 1), ProblemCode.SCHEDULE_CONFLICT);
    assertThat(store.find(pending.id()).orElseThrow().status())
        .isEqualTo(SubstitutionStatus.PENDING_SUBSTITUTE);
  }
}
