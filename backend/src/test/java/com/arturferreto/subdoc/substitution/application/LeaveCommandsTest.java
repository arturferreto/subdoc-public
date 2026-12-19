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
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.inStatus;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.arturferreto.subdoc.academic.application.InMemoryAcademicStore;
import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.notification.domain.Notification;
import com.arturferreto.subdoc.notification.domain.NotificationType;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import com.arturferreto.subdoc.substitution.application.CreateLeave.Created;
import com.arturferreto.subdoc.substitution.application.CreateLeave.NewLeave;
import com.arturferreto.subdoc.substitution.application.CreateLeave.NewLesson;
import com.arturferreto.subdoc.substitution.application.LeaveCommands.AcceptItem;
import com.arturferreto.subdoc.substitution.application.LeaveCommands.LessonResult;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore.Member;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionTransaction;
import com.arturferreto.subdoc.substitution.domain.Person;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import com.arturferreto.subdoc.substitution.domain.SubstitutionSummary;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.function.Function;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class LeaveCommandsTest {

  private static final String WED = "2026-10-14";
  private static final String NEXT_WED = "2026-10-21";

  private static final Teacher ANA =
      new Teacher(new UserId("ana"), "Ana Lima", Role.TEACHER, true, 3);
  private static final Teacher BIA =
      new Teacher(new UserId("bia"), "Bia Reis", Role.TEACHER, true, 1);
  private static final Teacher CAIO =
      new Teacher(new UserId("caio"), "Caio Dias", Role.TEACHER, true, 1);
  private static final Teacher DIRECTOR =
      new Teacher(new UserId("dir"), "Dora Diretora", Role.ADMIN, true, 0);
  private static final Teacher BOSS =
      new Teacher(new UserId("boss"), "Beto Chefe", Role.ADMIN, true, 0);

  private static final CurrentUser AS_ANA = new CurrentUser(ANA.id(), Role.TEACHER, "ana@x");
  private static final CurrentUser AS_BIA = new CurrentUser(BIA.id(), Role.TEACHER, "bia@x");
  private static final CurrentUser AS_CAIO = new CurrentUser(CAIO.id(), Role.TEACHER, "caio@x");
  private static final CurrentUser AS_DIRECTOR =
      new CurrentUser(DIRECTOR.id(), Role.ADMIN, "dir@x");

  private final InMemoryAcademicStore academic = new InMemoryAcademicStore();

  private int failTheNth;

  private List<SubstitutionSummary> staleLessons;

  private final InMemorySubstitutionStore store =
      new InMemorySubstitutionStore(academic::findTeacher) {
        @Override
        public <T> T inTransaction(Function<SubstitutionTransaction, T> work) {
          if (failTheNth > 0 && --failTheNth == 0) {
            throw new IllegalStateException("The instance went away");
          }
          return super.inTransaction(work);
        }

        @Override
        public List<SubstitutionSummary> findLeaveLessons(String leaveId) {
          return staleLessons != null ? staleLessons : super.findLeaveLessons(leaveId);
        }
      };
  private final CreateLeave leaves =
      new CreateLeave(
          store,
          academic,
          CLOCK,
          new CreateSubstitution(store, academic, CLOCK),
          Executors::newSingleThreadExecutor);
  private final LeaveCommands commands =
      new LeaveCommands(
          store,
          CLOCK,
          new AnswerSubstitution(store, academic, CLOCK),
          new CancelSubstitution(store, CLOCK),
          new UpdateSubstitution(store, academic, CLOCK),
          Executors::newSingleThreadExecutor);

  @BeforeEach
  void seed() {
    academic.add(COURSE);
    academic.add(FIRST_YEAR);
    List.of(PHYSICS, MATH).forEach(academic::add);
    List.of(PHYSICS_1, MATH_1).forEach(academic::add);
    List.of(FIRST, SECOND, THIRD, FOURTH).forEach(academic::add);
    List.of(ANA, BIA, CAIO, DIRECTOR, BOSS).forEach(academic::add);
    academic.add(lesson("a1", ANA, PHYSICS_1, FIRST, "WEDNESDAY"));
    academic.add(lesson("a2", ANA, PHYSICS_1, SECOND, "WEDNESDAY"));
    academic.add(lesson("a4", ANA, PHYSICS_1, FOURTH, "WEDNESDAY"));
    academic.add(lesson("b3", BIA, MATH_1, THIRD, "WEDNESDAY"));
    List.of(ANA, BIA, CAIO, DIRECTOR).forEach(t -> store.name(t.id(), t.name()));
    List.of(DIRECTOR, BOSS)
        .forEach(
            admin -> store.member(new Member(admin.id(), admin.name(), null, null, Role.ADMIN, 0)));
  }

  private static NewLesson activity(String date, Teacher substitute, String... slots) {
    return new NewLesson(
        PHYSICS_1.id().value(),
        date,
        List.of(slots),
        "ACTIVITY_APPLICATION",
        substitute == null ? null : substitute.id().value(),
        null);
  }

  private Created absence(CurrentUser actor, Teacher requester) {
    return leaves.create(
        actor,
        "1b9d6bcd-bbfd-4b2d-9b5d-ab8dfbbd4bed",
        new NewLeave(
            requester == null ? null : requester.id().value(),
            WED,
            NEXT_WED,
            "Congresso de ensino",
            true,
            List.of(
                activity(WED, BIA, "t1", "t2"),
                activity(WED, BIA, "t4"),
                activity(NEXT_WED, null, "t4"))));
  }

  private static String id(Created created, int lesson) {
    return created.results().get(lesson).substitution().id().value();
  }

  private List<Notification> to(Teacher person) {
    return store.notifications().stream().filter(n -> n.userId().equals(person.id())).toList();
  }

  private Substitution stored(String id) {
    return store.all().stream().filter(s -> s.id().value().equals(id)).findFirst().orElseThrow();
  }

  private static void assertCode(ThrowingCallable call, ProblemCode code) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(DomainException.class, ex -> assertThat(ex.code()).isEqualTo(code));
  }

  @Test
  void theSubstituteAcceptsAtOnceAndTheRequesterIsToldOncePerBatch() {
    Created created = absence(AS_ANA, null);
    int before = store.notifications().size();

    List<LessonResult> results =
        commands.accept(
            AS_BIA,
            created.leave().id(),
            List.of(new AcceptItem(id(created, 0), 1L), new AcceptItem(id(created, 1), 1L)));

    assertThat(results)
        .extracting(LessonResult::outcome)
        .containsExactly(LeaveLessonOutcome.DONE, LeaveLessonOutcome.DONE);
    assertThat(stored(id(created, 0)).status()).isEqualTo(SubstitutionStatus.CONFIRMED);
    assertThat(store.notifications().subList(before, store.notifications().size()))
        .extracting(
            n -> n.userId().value(), Notification::type, Notification::title, Notification::message)
        .containsExactly(
            tuple(
                "ana",
                NotificationType.SUBSTITUTE_ACCEPTED,
                "Bia Reis aceitou 2 aulas",
                "Afastamento de 14/10 a 21/10."));

    assertThat(
            commands.accept(
                AS_BIA,
                created.leave().id(),
                List.of(new AcceptItem(id(created, 0), 1L), new AcceptItem(id(created, 1), 1L))))
        .extracting(LessonResult::outcome)
        .containsOnly(LeaveLessonOutcome.DONE);
    assertThat(to(ANA)).hasSize(1);
  }

  @Test
  void aLaterBatchTellsAgainAndCountsWhatStillWaits() {
    Created created = absence(AS_ANA, null);

    commands.accept(AS_BIA, created.leave().id(), List.of(new AcceptItem(id(created, 0), 1L)));
    commands.accept(AS_BIA, created.leave().id(), List.of(new AcceptItem(id(created, 1), 1L)));

    assertThat(to(ANA))
        .extracting(Notification::title, Notification::message, Notification::leaveId)
        .containsExactly(
            tuple(
                "Bia Reis aceitou 1 aula",
                "Afastamento de 14/10 a 21/10. 1 aula ainda aguarda resposta.",
                created.leave().id()),
            tuple(
                "Bia Reis aceitou 1 aula", "Afastamento de 14/10 a 21/10.", created.leave().id()));
  }

  @Test
  void aLessonAcceptedBeforeIsNotCountedAgainInALaterBatch() {
    Created created = absence(AS_ANA, null);

    commands.accept(AS_BIA, created.leave().id(), List.of(new AcceptItem(id(created, 0), 1L)));
    commands.accept(
        AS_BIA,
        created.leave().id(),
        List.of(new AcceptItem(id(created, 0), 1L), new AcceptItem(id(created, 1), 1L)));

    assertThat(to(ANA))
        .extracting(Notification::title, Notification::substitutionId)
        .containsExactly(
            tuple("Bia Reis aceitou 1 aula", id(created, 0)),
            tuple("Bia Reis aceitou 1 aula", id(created, 1)));
  }

  @Test
  void aNewAcceptanceOfTheSameLessonAfterAReleaseIsToldAndItsRepetitionIsNot() {
    Created created =
        leaves.create(
            AS_ANA,
            "2c5ea4c0-4067-11e9-8bad-9b1deb4d3b7d",
            new NewLeave(
                null,
                WED,
                NEXT_WED,
                "Congresso de ensino",
                true,
                List.of(activity(NEXT_WED, BIA, "t4"))));
    String lesson = id(created, 0);
    commands.accept(AS_BIA, created.leave().id(), List.of(new AcceptItem(lesson, 1L)));
    new AnswerSubstitution(store, academic, CLOCK)
        .withdraw(AS_BIA, lesson, stored(lesson).version(), "Imprevisto");
    new UpdateSubstitution(store, academic, CLOCK)
        .changeSubstitute(AS_ANA, lesson, stored(lesson).version(), CAIO.id().value(), true);
    long designated = stored(lesson).version();

    commands.accept(AS_CAIO, created.leave().id(), List.of(new AcceptItem(lesson, designated)));
    commands.accept(AS_CAIO, created.leave().id(), List.of(new AcceptItem(lesson, designated)));

    assertThat(stored(lesson).substitute().id()).isEqualTo(CAIO.id());
    assertThat(to(ANA))
        .filteredOn(n -> n.type() == NotificationType.SUBSTITUTE_ACCEPTED)
        .extracting(Notification::title)
        .containsExactly("Bia Reis aceitou 1 aula", "Caio Dias aceitou 1 aula");
  }

  @Test
  void aRepetitionAfterACrashBeforeTheNoticeOfAnAcceptanceSendsIt() {
    Created created = absence(AS_ANA, null);
    failTheNth = 2;

    assertThatThrownBy(
            () ->
                commands.accept(
                    AS_BIA, created.leave().id(), List.of(new AcceptItem(id(created, 0), 1L))))
        .isInstanceOf(IllegalStateException.class);
    assertThat(stored(id(created, 0)).status()).isEqualTo(SubstitutionStatus.CONFIRMED);
    assertThat(to(ANA)).isEmpty();

    commands.accept(AS_BIA, created.leave().id(), List.of(new AcceptItem(id(created, 0), 1L)));

    assertThat(to(ANA)).extracting(Notification::title).containsExactly("Bia Reis aceitou 1 aula");
  }

  @Test
  void eachLessonIsReadAgainRightBeforeItsCancellation() {
    Created created = absence(AS_ANA, null);
    staleLessons = store.findLeaveLessons(created.leave().id());
    commands.accept(AS_BIA, created.leave().id(), List.of(new AcceptItem(id(created, 0), 1L)));

    List<LessonResult> results = commands.cancel(AS_ANA, created.leave().id(), "Voltei antes");

    assertThat(results).extracting(LessonResult::outcome).containsOnly(LeaveLessonOutcome.DONE);
    assertThat(stored(id(created, 0)).status()).isEqualTo(SubstitutionStatus.CANCELLED);
  }

  @Test
  void aLessonASwapDependentHoldsIsReportedAndTheOthersAreCancelled() {
    Created created =
        leaves.create(
            AS_ANA,
            "2c5ea4c0-4067-11e9-8bad-9b1deb4d3b7d",
            new NewLeave(
                null,
                WED,
                "2026-10-20",
                "Congresso de ensino",
                true,
                List.of(
                    new NewLesson(
                        PHYSICS_1.id().value(),
                        WED,
                        List.of("t4"),
                        "CLASS_SWAP",
                        null,
                        new CreateSubstitution.SwapInput(
                            BIA.id().value(), MATH_1.id().value(), NEXT_WED, List.of("t3"))),
                    activity(WED, null, "t1", "t2"))));
    assertThat(created.results().get(0).drop()).isNull();
    assertThat(
            commands.accept(
                AS_BIA, created.leave().id(), List.of(new AcceptItem(id(created, 0), 1L))))
        .extracting(r -> r.outcome(), r -> r.problem() == null ? null : r.problem().code())
        .containsExactly(tuple(LeaveLessonOutcome.DONE, null));
    new CreateSubstitution(store, academic, CLOCK)
        .create(
            AS_ANA,
            null,
            new CreateSubstitution.NewSubstitution(
                null,
                PHYSICS_1.id().value(),
                NEXT_WED,
                List.of("t3"),
                "Consulta",
                "ACTIVITY_APPLICATION",
                true,
                null,
                null));

    List<LessonResult> results = commands.cancel(AS_ANA, created.leave().id(), "Voltei antes");

    assertThat(results)
        .extracting(r -> r.outcome(), r -> r.problem() == null ? null : r.problem().code())
        .containsExactly(
            tuple(LeaveLessonOutcome.DONE, null),
            tuple(LeaveLessonOutcome.FAILED, ProblemCode.DEPENDENT_SUBSTITUTION_EXISTS));
    assertThat(stored(id(created, 0)).status()).isEqualTo(SubstitutionStatus.CONFIRMED);
  }

  @Test
  void onlyTheDesignatedTeacherAcceptsAndEachItemAnswersForItself() {
    Created created = absence(AS_ANA, null);

    List<LessonResult> asAdmin =
        commands.accept(
            AS_DIRECTOR, created.leave().id(), List.of(new AcceptItem(id(created, 0), 1L)));
    List<LessonResult> mixed =
        commands.accept(
            AS_BIA,
            created.leave().id(),
            List.of(
                new AcceptItem(id(created, 0), 7L),
                new AcceptItem("elsewhere", 1L),
                new AcceptItem(id(created, 1), 1L)));

    assertThat(asAdmin.getFirst().problem().code())
        .isEqualTo(ProblemCode.NOT_DESIGNATED_SUBSTITUTE);
    assertThat(mixed)
        .extracting(r -> r.outcome(), r -> r.problem() == null ? null : r.problem().code())
        .containsExactly(
            tuple(LeaveLessonOutcome.FAILED, ProblemCode.VERSION_MISMATCH),
            tuple(LeaveLessonOutcome.FAILED, ProblemCode.NOT_FOUND),
            tuple(LeaveLessonOutcome.DONE, null));
    assertThat(stored(id(created, 0)).status()).isEqualTo(SubstitutionStatus.WAITING_CONFIRMATION);
    assertThatThrownBy(
            () ->
                commands.accept(
                    AS_BIA,
                    created.leave().id(),
                    List.of(
                        new AcceptItem(id(created, 0), 1L), new AcceptItem(id(created, 0), 1L))))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex ->
                assertThat(ex.violations())
                    .extracting(FieldViolation::field, FieldViolation::code)
                    .containsExactly(
                        tuple("items[1].substitution_id", FieldErrorCode.INVALID_VALUE)));
    assertCode(
        () -> commands.accept(AS_BIA, "no-such-absence", List.of(new AcceptItem("x", 1L))),
        ProblemCode.NOT_FOUND);
  }

  @Test
  void cancellingTheAbsenceCancelsTheOpenLessonsSkipsTheClosedAndTellsEachPersonOnce() {
    Created created = absence(AS_ANA, null);
    Substitution completed = stored(id(created, 1));
    store.inTransaction(
        tx -> {
          tx.save(
              inStatus(completed, SubstitutionStatus.COMPLETED, new Person(BIA.id(), BIA.name())));
          return null;
        });
    int before = store.notifications().size();

    List<LessonResult> results = commands.cancel(AS_ANA, created.leave().id(), "Voltei antes");

    assertThat(results)
        .extracting(LessonResult::outcome)
        .containsExactly(
            LeaveLessonOutcome.DONE, LeaveLessonOutcome.SKIPPED, LeaveLessonOutcome.DONE);
    assertThat(stored(id(created, 0)).status()).isEqualTo(SubstitutionStatus.CANCELLED);
    assertThat(stored(id(created, 2)).cancellation().reason()).isEqualTo("Voltei antes");
    assertThat(store.notifications().subList(before, store.notifications().size()))
        .extracting(n -> n.userId().value(), Notification::type, Notification::message)
        .containsExactlyInAnyOrder(
            tuple(
                "bia",
                NotificationType.SUBSTITUTION_CANCELLED,
                "Ana Lima cancelou o afastamento: a aula que você ia substituir, em 14/10."),
            tuple(
                "dir",
                NotificationType.SUBSTITUTION_CANCELLED,
                "Ana Lima · 14/10 a 21/10 · 1 aula sem substituto."),
            tuple(
                "boss",
                NotificationType.SUBSTITUTION_CANCELLED,
                "Ana Lima · 14/10 a 21/10 · 1 aula sem substituto."));
    int after = store.notifications().size();

    assertThat(commands.cancel(AS_ANA, created.leave().id(), "Voltei antes"))
        .extracting(LessonResult::outcome)
        .containsExactly(
            LeaveLessonOutcome.DONE, LeaveLessonOutcome.SKIPPED, LeaveLessonOutcome.DONE);
    assertThat(store.notifications()).hasSize(after);
    assertCode(() -> commands.cancel(AS_BIA, created.leave().id(), "x"), ProblemCode.FORBIDDEN);
  }

  @Test
  void anAdminCancelsOnBehalfAndTheRequesterIsToldOnce() {
    Created created = absence(AS_ANA, null);

    commands.cancel(AS_DIRECTOR, created.leave().id(), "Evento adiado");

    assertThat(to(ANA))
        .filteredOn(n -> n.type() == NotificationType.SUBSTITUTION_CANCELLED)
        .extracting(Notification::message)
        .containsExactly("Dora Diretora cancelou o seu afastamento de 14/10 a 21/10: 3 aulas.");
    assertThat(to(DIRECTOR))
        .extracting(Notification::type)
        .doesNotContain(NotificationType.SUBSTITUTION_CANCELLED);
  }

  @Test
  void onlyTheRequesterGivesTheOpenLessonsANewJustification() {
    Created created = absence(AS_DIRECTOR, ANA);
    commands.cancel(AS_ANA, created.leave().id(), "Uma aula a menos");
    Created again = absence(AS_ANA, null);
    long version = stored(id(again, 0)).version();
    int notices = store.notifications().size();

    List<LessonResult> results =
        commands.justify(AS_ANA, again.leave().id(), "Congresso nacional de ensino", true);

    assertThat(results).extracting(LessonResult::outcome).containsOnly(LeaveLessonOutcome.DONE);
    assertThat(stored(id(again, 0)).justification().value())
        .isEqualTo("Congresso nacional de ensino");
    assertThat(stored(id(again, 0)).version()).isEqualTo(version + 1);
    commands.justify(AS_ANA, again.leave().id(), "Congresso nacional de ensino", true);
    assertThat(stored(id(again, 0)).version()).isEqualTo(version + 1);
    assertThat(store.notifications()).hasSize(notices);
    assertThat(commands.justify(AS_ANA, created.leave().id(), "Outro texto", true))
        .extracting(LessonResult::outcome)
        .containsOnly(LeaveLessonOutcome.SKIPPED);
    assertCode(
        () -> commands.justify(AS_DIRECTOR, created.leave().id(), "Outro texto", true),
        ProblemCode.JUSTIFICATION_OWNER_ONLY);
    assertThatThrownBy(() -> commands.justify(AS_ANA, again.leave().id(), "Texto", false))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex ->
                assertThat(ex.violations())
                    .extracting(FieldViolation::code)
                    .containsExactly(FieldErrorCode.ACTIVITY_DECLARATION_REQUIRED));
  }
}
