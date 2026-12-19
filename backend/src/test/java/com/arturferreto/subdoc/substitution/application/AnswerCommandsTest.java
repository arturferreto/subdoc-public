package com.arturferreto.subdoc.substitution.application;

import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.COURSE;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.FIRST_YEAR;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.PHYSICS;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.PHYSICS_1;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.PHYSICS_2;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.SECOND;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.SECOND_YEAR;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.lesson;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CAMPUS;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CLOCK;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arturferreto.subdoc.academic.application.InMemoryAcademicStore;
import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import com.arturferreto.subdoc.substitution.application.AnswerSubstitution.Answered;
import com.arturferreto.subdoc.substitution.application.CreateSubstitution.NewSubstitution;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore.Member;
import com.arturferreto.subdoc.substitution.domain.Conflict;
import com.arturferreto.subdoc.substitution.domain.ConflictCode;
import com.arturferreto.subdoc.substitution.domain.LockEntry;
import com.arturferreto.subdoc.substitution.domain.Release;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionEventType;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class AnswerCommandsTest {

  private static final String WEDNESDAY = "2026-10-14";
  private static final String NEXT_WEDNESDAY = "2026-10-21";

  private static final Teacher ANA = teacher("ana", "Ana Lima", Role.TEACHER);
  private static final Teacher BIA = teacher("bia", "Bia Reis", Role.TEACHER);
  private static final Teacher CID = teacher("cid", "Cid Moura", Role.TEACHER);
  private static final Teacher DORA = teacher("dora", "Dora Diretora", Role.ADMIN);
  private static final Teacher EVA = teacher("eva", "Eva Gestora", Role.ADMIN);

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
  private final GetSubstitution get = new GetSubstitution(store);
  private final UpdateSubstitution update = new UpdateSubstitution(store, academic, CLOCK);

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
    List.of(DORA, EVA)
        .forEach(
            admin -> store.member(new Member(admin.id(), admin.name(), null, null, Role.ADMIN, 0)));
    academic.add(lesson("l1", ANA, PHYSICS_1, SECOND, "WEDNESDAY"));
  }

  private Substitution waitingForBia(String date) {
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
            BIA.id().value(),
            null));
  }

  private List<LockEntry> lockOf(Teacher teacher, String date) {
    return store.lock("teacher_" + teacher.id().value() + "_" + date).orElseThrow().entries();
  }

  private static void assertCode(ThrowingCallable call, ProblemCode code) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(DomainException.class, ex -> assertThat(ex.code()).isEqualTo(code));
  }

  @Test
  void row14TheSubstituteAcceptsAndEveryEntryOfTheirLockIsConfirmed() {
    Substitution waiting = waitingForBia(WEDNESDAY);

    Answered accepted = answer.accept(AS_BIA, waiting.id().value(), 1);

    assertThat(accepted.substitution().status()).isEqualTo(SubstitutionStatus.CONFIRMED);
    assertThat(accepted.actedOnBehalf()).isFalse();
    assertThat(lockOf(BIA, WEDNESDAY)).allMatch(LockEntry::confirmed);
    assertThat(store.events().getLast().type())
        .isEqualTo(SubstitutionEventType.SUBSTITUTE_ACCEPTED);
    assertThat(answer.accept(AS_BIA, waiting.id().value(), 1).substitution().version())
        .isEqualTo(2);
  }

  @Test
  void row14TheAcceptanceIsAllowedAfterTheDate() {
    Substitution waiting = waitingForBia(WEDNESDAY);
    AnswerSubstitution aWeekLater =
        new AnswerSubstitution(
            store, academic, Clock.fixed(Instant.parse("2026-10-21T13:00:00Z"), CAMPUS));

    assertThat(aWeekLater.accept(AS_BIA, waiting.id().value(), 1).substitution().status())
        .isEqualTo(SubstitutionStatus.CONFIRMED);
  }

  @Test
  void row14AnAdminAcceptsOnBehalfAndAnotherTeacherIsRefused() {
    Substitution waiting = waitingForBia(WEDNESDAY);

    assertCode(
        () -> answer.accept(AS_CID, waiting.id().value(), 1),
        ProblemCode.NOT_DESIGNATED_SUBSTITUTE);
    Answered accepted = answer.accept(AS_DORA, waiting.id().value(), 1);

    assertThat(accepted.actedOnBehalf()).isTrue();
    assertThat(accepted.substitution().confirmation().by().id()).isEqualTo(DORA.id());
    assertThat(store.events().getLast().actingForId()).isEqualTo(BIA.id());
    assertThat(store.lastNotified())
        .containsExactly("ana SUBSTITUTE_ACCEPTED", "bia ACTED_ON_YOUR_BEHALF");
  }

  @Test
  void row14TheAcceptanceChecksTheSubstituteAgain() {
    Substitution waiting = waitingForBia(WEDNESDAY);
    Substitution other = waitingForBia(NEXT_WEDNESDAY);
    academic.add(lesson("l2", BIA, PHYSICS_2, SECOND, "WEDNESDAY"));

    assertThatThrownBy(() -> answer.accept(AS_BIA, waiting.id().value(), 1))
        .isInstanceOfSatisfying(
            ScheduleConflictException.class,
            ex ->
                assertThat(ex.conflicts())
                    .extracting(Conflict::code)
                    .containsExactly(ConflictCode.SUBSTITUTE_REGULAR_CLASS_CONFLICT));
    assertThat(store.find(waiting.id()).orElseThrow().status())
        .isEqualTo(SubstitutionStatus.WAITING_CONFIRMATION);

    usersInTransaction.put(BIA.id(), new Teacher(BIA.id(), BIA.name(), Role.TEACHER, false, 1));
    assertCode(
        () -> answer.accept(AS_BIA, other.id().value(), 1), ProblemCode.SUBSTITUTE_NOT_ELIGIBLE);
  }

  @Test
  void row15TheDeclineReleasesTheSubstituteAndKeepsTheReasonForWhoMayReadIt() {
    Substitution waiting = waitingForBia(WEDNESDAY);

    Answered declined = answer.decline(AS_BIA, waiting.id().value(), 1, "Tenho reunião");

    assertThat(declined.substitution().status()).isEqualTo(SubstitutionStatus.PENDING_SUBSTITUTE);
    assertThat(declined.substitution().readerIds()).containsExactly(ANA.id());
    assertThat(lockOf(BIA, WEDNESDAY)).isEmpty();
    assertThat(store.releases(waiting.id()))
        .extracting(Release::kind, Release::reason)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple(Release.Kind.DECLINED, "Tenho reunião"));
    assertThat(store.events().getLast().type())
        .isEqualTo(SubstitutionEventType.SUBSTITUTE_DECLINED);
    assertThat(get.get(AS_ANA, waiting.id().value()).lastRelease().reason())
        .isEqualTo("Tenho reunião");
    assertThat(get.get(AS_BIA, waiting.id().value()).lastRelease()).isNotNull();
    assertThat(get.get(AS_DORA, waiting.id().value()).lastRelease()).isNotNull();
    assertThat(get.get(AS_CID, waiting.id().value()).lastRelease()).isNull();
    assertThat(store.lastNotified())
        .containsExactly(
            "ana SUBSTITUTE_DECLINED",
            "dora ADMIN_PENDING_SUBSTITUTE",
            "eva ADMIN_PENDING_SUBSTITUTE");
    assertThat(store.notifications())
        .allSatisfy(n -> assertThat(n.title() + n.message()).doesNotContain("Tenho reunião"));
    int dispatched = store.dispatched().size();
    assertThat(answer.decline(AS_BIA, waiting.id().value(), 1, "Tenho reunião").release())
        .isNotNull();
    assertThat(store.releases(waiting.id())).hasSize(1);
    assertThat(store.dispatched()).hasSize(dispatched);
  }

  @Test
  void row15AnAdminDeclinesOnBehalf() {
    Substitution waiting = waitingForBia(WEDNESDAY);

    Answered declined = answer.decline(AS_DORA, waiting.id().value(), 1, "Avisou por telefone");

    assertThat(declined.actedOnBehalf()).isTrue();
    assertThat(declined.release().actedBy().id()).isEqualTo(DORA.id());
    assertThat(declined.release().teacher().id()).isEqualTo(BIA.id());
    assertThat(store.lastNotified())
        .containsExactly(
            "ana SUBSTITUTE_DECLINED", "bia ACTED_ON_YOUR_BEHALF", "eva ADMIN_PENDING_SUBSTITUTE");
  }

  @Test
  void aStaleAnswerAfterAnotherWriteOfTheSameActorIsNotARetry() {
    String removed = waitingForBia(WEDNESDAY).id().value();
    update.removeSubstitute(AS_DORA, removed, 1);

    assertCode(() -> answer.decline(AS_DORA, removed, 1, "x"), ProblemCode.VERSION_MISMATCH);
    assertThat(store.releases(new SubstitutionId(removed))).isEmpty();

    String edited = waitingForBia(NEXT_WEDNESDAY).id().value();
    answer.accept(AS_DORA, edited, 1);
    new UpdateSubstitution(store, academic, Clock.offset(CLOCK, Duration.ofMinutes(1)))
        .updateJustification(AS_ANA, edited, 2, "Consulta remarcada", true);

    assertCode(() -> answer.accept(AS_DORA, edited, 2), ProblemCode.VERSION_MISMATCH);
  }

  @Test
  void theReplacedSubstituteNoLongerAnswersAndWhoDeclinedCanBeDesignatedAgain() {
    Substitution waiting = waitingForBia(WEDNESDAY);
    String id = waiting.id().value();
    update.changeSubstitute(AS_ANA, id, 1, CID.id().value(), true);

    assertCode(() -> answer.accept(AS_BIA, id, 1), ProblemCode.VERSION_MISMATCH);
    assertCode(() -> answer.accept(AS_BIA, id, 2), ProblemCode.NOT_DESIGNATED_SUBSTITUTE);

    answer.decline(AS_CID, id, 2, "Tenho reunião");
    Substitution again =
        update.changeSubstitute(AS_ANA, id, 3, CID.id().value(), true).substitution();

    assertThat(again.status()).isEqualTo(SubstitutionStatus.WAITING_CONFIRMATION);
    assertThat(again.substitute().id()).isEqualTo(CID.id());
  }

  @Test
  void row16TheSubstituteWithdrawsBeforeTheFirstTimeSlotOnly() {
    Substitution waiting = waitingForBia(NEXT_WEDNESDAY);
    answer.accept(AS_BIA, waiting.id().value(), 1);

    AnswerSubstitution atTheStart =
        new AnswerSubstitution(
            store, academic, Clock.fixed(Instant.parse("2026-10-21T11:20:00Z"), CAMPUS));
    assertCode(
        () -> atTheStart.withdraw(AS_BIA, waiting.id().value(), 2, "Fiquei doente"),
        ProblemCode.WITHDRAWAL_DEADLINE_PASSED);
    assertCode(
        () -> answer.withdraw(AS_DORA, waiting.id().value(), 2, "x"),
        ProblemCode.NOT_DESIGNATED_SUBSTITUTE);

    Answered withdrawn = answer.withdraw(AS_BIA, waiting.id().value(), 2, "Fiquei doente");

    assertThat(withdrawn.substitution().status()).isEqualTo(SubstitutionStatus.PENDING_SUBSTITUTE);
    assertThat(withdrawn.substitution().confirmation()).isNull();
    assertThat(lockOf(BIA, NEXT_WEDNESDAY)).isEmpty();
    assertThat(store.releases(waiting.id()).getLast().kind()).isEqualTo(Release.Kind.WITHDRAWN);
    assertThat(store.lastNotified())
        .containsExactly(
            "ana SUBSTITUTE_WITHDRAWN", "dora SUBSTITUTE_WITHDRAWN", "eva SUBSTITUTE_WITHDRAWN");
    assertThat(answer.withdraw(AS_BIA, waiting.id().value(), 2, "Fiquei doente").release().kind())
        .isEqualTo(Release.Kind.WITHDRAWN);
    assertThat(store.releases(waiting.id())).hasSize(1);
  }
}
