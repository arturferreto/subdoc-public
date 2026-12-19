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
import com.arturferreto.subdoc.substitution.application.CreateSubstitution.LeaveLesson;
import com.arturferreto.subdoc.substitution.application.CreateSubstitution.NewSubstitution;
import com.arturferreto.subdoc.substitution.application.CreateSubstitution.SwapInput;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore.Member;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionTransaction;
import com.arturferreto.subdoc.substitution.domain.LeaveLessonDrop;
import com.arturferreto.subdoc.substitution.domain.LeaveRef;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import com.arturferreto.subdoc.substitution.domain.SubstitutionType;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.function.Function;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CreateLeaveTest {

  private static final String WED = "2026-10-14";

  private static final String NEXT_WED = "2026-10-21";

  private static final String KEY = "1b9d6bcd-bbfd-4b2d-9b5d-ab8dfbbd4bed";

  private static final Teacher ANA =
      new Teacher(new UserId("ana"), "Ana Lima", Role.TEACHER, true, 3);
  private static final Teacher BIA =
      new Teacher(new UserId("bia"), "Bia Reis", Role.TEACHER, true, 1);
  private static final Teacher CAIO =
      new Teacher(new UserId("caio"), "Caio Dias", Role.TEACHER, true, 1);
  private static final Teacher GONE =
      new Teacher(new UserId("gone"), "Gil Saiu", Role.TEACHER, false, 0);
  private static final Teacher DIRECTOR =
      new Teacher(new UserId("dir"), "Dora Diretora", Role.ADMIN, true, 0);
  private static final Teacher BOSS =
      new Teacher(new UserId("boss"), "Beto Chefe", Role.ADMIN, true, 0);

  private static final CurrentUser AS_ANA = new CurrentUser(ANA.id(), Role.TEACHER, "ana@x");
  private static final CurrentUser AS_BIA = new CurrentUser(BIA.id(), Role.TEACHER, "bia@x");
  private static final CurrentUser AS_DIRECTOR =
      new CurrentUser(DIRECTOR.id(), Role.ADMIN, "dir@x");

  private final InMemoryAcademicStore academic = new InMemoryAcademicStore();
  private final InMemorySubstitutionStore store =
      new InMemorySubstitutionStore(academic::findTeacher);
  private final CreateSubstitution create = new CreateSubstitution(store, academic, CLOCK);
  private final CreateLeave leaves =
      new CreateLeave(store, academic, CLOCK, create, Executors::newSingleThreadExecutor);

  @BeforeEach
  void seed() {
    List.of(COURSE).forEach(academic::add);
    List.of(FIRST_YEAR, SECOND_YEAR).forEach(academic::add);
    List.of(PHYSICS, MATH).forEach(academic::add);
    List.of(PHYSICS_1, MATH_1, PHYSICS_2).forEach(academic::add);
    List.of(FIRST, SECOND, THIRD, FOURTH).forEach(academic::add);
    List.of(ANA, BIA, CAIO, GONE, DIRECTOR, BOSS).forEach(academic::add);
    academic.add(lesson("a1", ANA, PHYSICS_1, FIRST, "WEDNESDAY"));
    academic.add(lesson("a2", ANA, PHYSICS_1, SECOND, "WEDNESDAY"));
    academic.add(lesson("a4", ANA, PHYSICS_1, FOURTH, "WEDNESDAY"));
    academic.add(lesson("b3", BIA, MATH_1, THIRD, "WEDNESDAY"));
    academic.add(lesson("c1", CAIO, PHYSICS_2, FIRST, "WEDNESDAY"));
    List.of(ANA, BIA, CAIO).forEach(t -> store.name(t.id(), t.name()));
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

  private static NewLesson swap(String date, Teacher teacher, String swapDate) {
    return new NewLesson(
        PHYSICS_1.id().value(),
        date,
        List.of("t4"),
        "CLASS_SWAP",
        null,
        new SwapInput(teacher.id().value(), MATH_1.id().value(), swapDate, List.of("t3")));
  }

  private static NewLeave leave(String start, String end, NewLesson... lessons) {
    return onBehalfOf(null, start, end, lessons);
  }

  private static NewLeave onBehalfOf(
      Teacher requester, String start, String end, NewLesson... lessons) {
    return new NewLeave(
        requester == null ? null : requester.id().value(),
        start,
        end,
        "Congresso de ensino",
        true,
        List.of(lessons));
  }

  private List<Notification> to(Teacher person) {
    return store.notifications().stream().filter(n -> n.userId().equals(person.id())).toList();
  }

  private Substitution stored(LeaveLesson result) {
    return store.find(result.substitution().id()).orElseThrow();
  }

  private static void assertViolations(ThrowingCallable call, FieldViolation... expected) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(
            DomainException.class,
            ex ->
                assertThat(ex.violations())
                    .extracting(FieldViolation::field, FieldViolation::code)
                    .containsExactly(
                        java.util.Arrays.stream(expected)
                            .map(v -> tuple(v.field(), v.code()))
                            .toArray(org.assertj.core.groups.Tuple[]::new)));
  }

  private static FieldViolation on(String field, FieldErrorCode code) {
    return new FieldViolation(field, code, "-");
  }

  @Test
  void recordsEveryLessonOfTheAbsenceAndTellsEachPersonOnce() {
    Created created =
        leaves.create(
            AS_ANA,
            KEY,
            leave(
                WED,
                NEXT_WED,
                activity(WED, BIA, "t1", "t2"),
                activity(WED, BIA, "t4"),
                activity(NEXT_WED, null, "t1", "t2"),
                activity(NEXT_WED, BIA, "t4")));

    LeaveRef leave = created.leave();
    assertThat(leave.startDate()).hasToString(WED);
    assertThat(leave.endDate()).hasToString(NEXT_WED);
    assertThat(created.results())
        .extracting(LeaveLesson::outcome, LeaveLesson::drop, LeaveLesson::problem)
        .containsOnly(tuple(LeaveLessonOutcome.DONE, null, null));
    assertThat(created.results())
        .extracting(r -> stored(r).leave(), r -> stored(r).status())
        .containsExactly(
            tuple(leave, SubstitutionStatus.WAITING_CONFIRMATION),
            tuple(leave, SubstitutionStatus.WAITING_CONFIRMATION),
            tuple(leave, SubstitutionStatus.PENDING_SUBSTITUTE),
            tuple(leave, SubstitutionStatus.WAITING_CONFIRMATION));
    assertThat(store.notifications())
        .extracting(
            n -> n.userId().value(),
            Notification::type,
            Notification::title,
            Notification::message,
            Notification::substitutionId,
            Notification::leaveId)
        .containsExactlyInAnyOrder(
            tuple(
                "bia",
                NotificationType.SUBSTITUTE_REQUESTED,
                "Indicação para substituir 3 aulas",
                "Ana Lima · Qua, 14/10 e qua, 21/10. Toque para responder.",
                created.results().get(0).substitution().id().value(),
                leave.id()),
            tuple(
                "dir",
                NotificationType.ADMIN_PENDING_SUBSTITUTE,
                "Novo afastamento: Ana Lima",
                "14/10 a 21/10 · 4 aulas, 1 sem substituto.",
                created.results().get(0).substitution().id().value(),
                leave.id()),
            tuple(
                "boss",
                NotificationType.ADMIN_PENDING_SUBSTITUTE,
                "Novo afastamento: Ana Lima",
                "14/10 a 21/10 · 4 aulas, 1 sem substituto.",
                created.results().get(0).substitution().id().value(),
                leave.id()));
    assertThat(store.dispatched()).hasSize(1);
  }

  @Test
  void aConflictOfTheRequesterLeavesTheLessonOutEvenWhenTheSubstituteFailsToo() {
    create.create(
        AS_ANA,
        null,
        new NewSubstitution(
            null,
            PHYSICS_1.id().value(),
            WED,
            List.of("t1", "t2"),
            "Consulta",
            "ACTIVITY_APPLICATION",
            true,
            null,
            null));

    Created created =
        leaves.create(
            AS_ANA,
            KEY,
            leave(WED, NEXT_WED, activity(WED, CAIO, "t1", "t2"), activity(WED, BIA, "t4")));

    LeaveLesson failed = created.results().get(0);
    assertThat(failed.outcome()).isEqualTo(LeaveLessonOutcome.FAILED);
    assertThat(failed.substitution()).isNull();
    assertThat(failed.problem().code()).isEqualTo(ProblemCode.SCHEDULE_CONFLICT);
    assertThat(failed.problem().conflicts())
        .extracting(c -> c.get("code"))
        .isNotEmpty()
        .doesNotContain("SUBSTITUTE_REGULAR_CLASS_CONFLICT", "SUBSTITUTE_SCHEDULE_CONFLICT");
    assertThat(created.results().get(1).outcome()).isEqualTo(LeaveLessonOutcome.DONE);
    assertThat(to(CAIO)).isEmpty();
  }

  @Test
  void aSubstituteWhoCannotTakeTheLessonIsDroppedAndNotTold() {
    Created created =
        leaves.create(AS_ANA, KEY, leave(WED, NEXT_WED, activity(WED, CAIO, "t1", "t2")));

    LeaveLesson lesson = created.results().getFirst();
    assertThat(lesson.outcome()).isEqualTo(LeaveLessonOutcome.DONE);
    assertThat(lesson.drop().kind()).isEqualTo(LeaveLessonDrop.SUBSTITUTE);
    assertThat(lesson.drop().teacherId()).isEqualTo(CAIO.id());
    assertThat(lesson.drop().teacherName()).isEqualTo("Caio Dias");
    assertThat(lesson.drop().problem().code()).isEqualTo(ProblemCode.SCHEDULE_CONFLICT);
    assertThat(lesson.drop().problem().conflicts())
        .extracting(c -> c.get("code"), c -> c.get("teacher_name"))
        .contains(tuple("SUBSTITUTE_REGULAR_CLASS_CONFLICT", "Caio Dias"));
    Substitution stored = stored(lesson);
    assertThat(stored.status()).isEqualTo(SubstitutionStatus.PENDING_SUBSTITUTE);
    assertThat(stored.substitute()).isNull();
    assertThat(to(CAIO)).isEmpty();
    assertThat(to(BOSS))
        .extracting(Notification::type)
        .containsExactly(NotificationType.ADMIN_PENDING_SUBSTITUTE);
  }

  @Test
  void aSwapThatCannotBeMadeBecomesAnActivityApplicationWithoutSubstitute() {
    Created created =
        leaves.create(
            AS_ANA,
            KEY,
            leave(
                WED, "2026-10-20", swap(WED, DIRECTOR, NEXT_WED), activity(WED, BIA, "t1", "t2")));

    LeaveLesson demoted = created.results().get(0);
    assertThat(demoted.outcome()).isEqualTo(LeaveLessonOutcome.DONE);
    assertThat(demoted.drop().kind()).isEqualTo(LeaveLessonDrop.SWAP);
    assertThat(demoted.drop().teacherName()).isEqualTo("Dora Diretora");
    assertThat(demoted.drop().problem().code()).isEqualTo(ProblemCode.SUBSTITUTE_NOT_ELIGIBLE);
    Substitution stored = stored(demoted);
    assertThat(stored.type()).isEqualTo(SubstitutionType.ACTIVITY_APPLICATION);
    assertThat(stored.status()).isEqualTo(SubstitutionStatus.PENDING_SUBSTITUTE);
    assertThat(stored.classSwap()).isNull();
    assertThat(stored.activityDeclaredById()).isEqualTo(ANA.id());
    assertThat(to(DIRECTOR))
        .extracting(Notification::type)
        .containsExactly(NotificationType.ADMIN_PENDING_SUBSTITUTE);
  }

  @Test
  void aSwapSideOnANonSchoolDayAlsoDemotesTheLesson() {
    Created created =
        leaves.create(AS_ANA, KEY, leave(WED, "2026-10-20", swap(WED, BIA, "2026-10-24")));

    LeaveLesson demoted = created.results().getFirst();
    assertThat(demoted.drop().kind()).isEqualTo(LeaveLessonDrop.SWAP);
    assertThat(demoted.drop().problem().code()).isEqualTo(ProblemCode.NON_SCHOOL_DAY);
    assertThat(stored(demoted).type()).isEqualTo(SubstitutionType.ACTIVITY_APPLICATION);
    assertThat(to(BIA)).isEmpty();
  }

  @Test
  void aSwapThatCanBeMadeWaitsForTheSwapTeacher() {
    Created created =
        leaves.create(AS_ANA, KEY, leave(WED, "2026-10-20", swap(WED, BIA, NEXT_WED)));

    LeaveLesson lesson = created.results().getFirst();
    assertThat(lesson.drop()).isNull();
    Substitution stored = stored(lesson);
    assertThat(stored.type()).isEqualTo(SubstitutionType.CLASS_SWAP);
    assertThat(stored.status()).isEqualTo(SubstitutionStatus.WAITING_CONFIRMATION);
    assertThat(to(BIA))
        .extracting(Notification::type, Notification::title)
        .containsExactly(
            tuple(NotificationType.SUBSTITUTE_REQUESTED, "Indicação para substituir 1 aula"));
  }

  private static NewLesson swapOf(String slot, Teacher teacher, String swapDate) {
    return new NewLesson(
        PHYSICS_1.id().value(),
        WED,
        List.of(slot),
        "CLASS_SWAP",
        null,
        new SwapInput(teacher.id().value(), MATH_1.id().value(), swapDate, List.of("t3")));
  }

  @Test
  void twoSwapsForOneReturnLessonLeaveTheSecondWithoutItsSwap() {
    Created created =
        leaves.create(
            AS_ANA,
            KEY,
            leave(WED, "2026-10-20", swapOf("t1", BIA, NEXT_WED), swapOf("t4", BIA, NEXT_WED)));

    assertThat(stored(created.results().get(0)).type()).isEqualTo(SubstitutionType.CLASS_SWAP);
    LeaveLesson second = created.results().get(1);
    assertThat(second.drop().kind()).isEqualTo(LeaveLessonDrop.SWAP);
    assertThat(second.drop().problem().code()).isEqualTo(ProblemCode.SCHEDULE_CONFLICT);
    assertThat(second.drop().problem().conflicts())
        .extracting(c -> c.get("side"), c -> c.get("date"))
        .contains(tuple("SWAP", NEXT_WED));
    assertThat(stored(second).type()).isEqualTo(SubstitutionType.ACTIVITY_APPLICATION);
    assertThat(to(BIA))
        .extracting(Notification::title)
        .containsExactly("Indicação para substituir 1 aula");
  }

  @Test
  void aSwapTeacherWhoTeachesAtTheOriginalTimeLeavesTheLessonWithoutTheSwap() {
    academic.add(lesson("b1", BIA, PHYSICS_2, FIRST, "WEDNESDAY"));

    Created created =
        leaves.create(AS_ANA, KEY, leave(WED, "2026-10-20", swapOf("t1", BIA, NEXT_WED)));

    LeaveLesson demoted = created.results().getFirst();
    assertThat(demoted.drop().kind()).isEqualTo(LeaveLessonDrop.SWAP);
    assertThat(demoted.drop().problem().conflicts())
        .extracting(c -> c.get("code"))
        .contains("SUBSTITUTE_REGULAR_CLASS_CONFLICT");
    assertThat(stored(demoted).status()).isEqualTo(SubstitutionStatus.PENDING_SUBSTITUTE);
    assertThat(to(BIA)).isEmpty();
  }

  @Test
  void aSubstituteNoLongerEligibleInTheTransactionIsDropped() {
    InMemorySubstitutionStore racing =
        new InMemorySubstitutionStore(
            id ->
                id.equals(BIA.id())
                    ? Optional.of(new Teacher(BIA.id(), BIA.name(), Role.TEACHER, false, 1))
                    : academic.findTeacher(id));
    CreateLeave withRace =
        new CreateLeave(
            racing,
            academic,
            CLOCK,
            new CreateSubstitution(racing, academic, CLOCK),
            Executors::newSingleThreadExecutor);

    LeaveLesson lesson =
        withRace
            .create(AS_ANA, KEY, leave(WED, NEXT_WED, activity(WED, BIA, "t4")))
            .results()
            .getFirst();

    assertThat(lesson.drop().kind()).isEqualTo(LeaveLessonDrop.SUBSTITUTE);
    assertThat(lesson.drop().problem().code()).isEqualTo(ProblemCode.SUBSTITUTE_NOT_ELIGIBLE);
    assertThat(lesson.substitution().status()).isEqualTo(SubstitutionStatus.PENDING_SUBSTITUTE);
  }

  @Test
  void aRepetitionAfterACrashBeforeTheNoticesSendsThem() {
    InMemorySubstitutionStore crashing =
        new InMemorySubstitutionStore(academic::findTeacher) {
          private int transactions;

          @Override
          public <T> T inTransaction(Function<SubstitutionTransaction, T> work) {
            if (++transactions == 5) {
              throw new IllegalStateException("The instance went away");
            }
            return super.inTransaction(work);
          }
        };
    List.of(ANA, BIA).forEach(t -> crashing.name(t.id(), t.name()));
    CreateLeave withCrash =
        new CreateLeave(
            crashing,
            academic,
            CLOCK,
            new CreateSubstitution(crashing, academic, CLOCK),
            Executors::newSingleThreadExecutor);
    NewLeave body = leave(WED, NEXT_WED, activity(WED, BIA, "t1", "t2"), activity(WED, BIA, "t4"));

    assertThatThrownBy(() -> withCrash.create(AS_ANA, KEY, body))
        .isInstanceOf(IllegalStateException.class);
    assertThat(crashing.all()).hasSize(2);
    assertThat(crashing.notifications()).isEmpty();

    Created again = withCrash.create(AS_ANA, KEY, body);

    assertThat(again.results())
        .extracting(LeaveLesson::outcome)
        .containsOnly(LeaveLessonOutcome.DONE);
    assertThat(crashing.all()).hasSize(2);
    assertThat(crashing.notifications())
        .extracting(n -> n.userId().value(), Notification::title)
        .containsExactly(tuple("bia", "Indicação para substituir 2 aulas"));
  }

  @Test
  void aRepetitionAfterMidnightOrOfARequesterGoneAnswersWhatWasCreated() {
    NewLeave body = leave(WED, NEXT_WED, activity(WED, BIA, "t4"));
    Created first = leaves.create(AS_ANA, KEY, body);
    Clock night = Clock.fixed(Instant.parse("2026-10-15T04:00:00Z"), CLOCK.getZone());
    academic.add(new Teacher(ANA.id(), ANA.name(), Role.TEACHER, false, 3));
    CreateLeave later =
        new CreateLeave(
            store,
            academic,
            night,
            new CreateSubstitution(store, academic, night),
            Executors::newSingleThreadExecutor);

    Created again = later.create(AS_ANA, KEY, body);

    assertThat(again.leave()).isEqualTo(first.leave());
    assertThat(again.results().getFirst().substitution().id())
        .isEqualTo(first.results().getFirst().substitution().id());
  }

  @Test
  void afterTheKeysDayALessonAlreadyCreatedComesBackAsADuplicate() {
    NewLeave body = leave(NEXT_WED, NEXT_WED, activity(NEXT_WED, BIA, "t4"));
    leaves.create(AS_ANA, KEY, body);
    Clock later = Clock.fixed(CLOCK.instant().plus(Duration.ofHours(25)), CLOCK.getZone());
    CreateLeave nextDay =
        new CreateLeave(
            store,
            academic,
            later,
            new CreateSubstitution(store, academic, later),
            Executors::newSingleThreadExecutor);

    Created again = nextDay.create(AS_ANA, KEY, body);

    assertThat(again.leave()).isNull();
    LeaveLesson lesson = again.results().getFirst();
    assertThat(lesson.problem().code()).isEqualTo(ProblemCode.SCHEDULE_CONFLICT);
    assertThat(lesson.problem().conflicts())
        .extracting(c -> c.get("code"))
        .contains("DUPLICATE_SUBSTITUTION");
    assertThat(store.all()).hasSize(1);
  }

  @Test
  void aRepetitionAnswersTheSameAndTellsNobodyAgain() {
    NewLeave body = leave(WED, NEXT_WED, activity(WED, CAIO, "t1", "t2"), activity(WED, BIA, "t4"));
    Created first = leaves.create(AS_ANA, KEY, body);
    int notices = store.notifications().size();

    Created again = leaves.create(AS_ANA, KEY, body);

    assertThat(again.leave()).isEqualTo(first.leave());
    assertThat(again.results())
        .extracting(
            r -> r.substitution().id(),
            LeaveLesson::outcome,
            LeaveLesson::drop,
            LeaveLesson::problem)
        .containsExactlyElementsOf(
            first.results().stream()
                .map(r -> tuple(r.substitution().id(), r.outcome(), r.drop(), r.problem()))
                .toList());
    assertThat(store.all()).hasSize(2);
    assertThat(store.notifications()).hasSize(notices);
    assertThatThrownBy(
            () -> leaves.create(AS_ANA, KEY, leave(WED, NEXT_WED, activity(WED, BIA, "t1", "t2"))))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> assertThat(ex.code()).isEqualTo(ProblemCode.IDEMPOTENCY_KEY_REUSED));
  }

  @Test
  void aRepetitionThatCreatesMoreLessonsTellsOnlyAboutThem() {
    Substitution taken =
        create.create(
            AS_ANA,
            null,
            new NewSubstitution(
                null,
                PHYSICS_1.id().value(),
                WED,
                List.of("t4"),
                "Consulta",
                "ACTIVITY_APPLICATION",
                true,
                null,
                null));
    NewLeave body = leave(WED, NEXT_WED, activity(WED, BIA, "t1", "t2"), activity(WED, BIA, "t4"));
    Created first = leaves.create(AS_ANA, KEY, body);
    assertThat(first.results())
        .extracting(LeaveLesson::outcome)
        .containsExactly(LeaveLessonOutcome.DONE, LeaveLessonOutcome.FAILED);
    new CancelSubstitution(store, CLOCK).cancel(AS_ANA, taken.id().value(), 1, "Engano");

    Created again = leaves.create(AS_ANA, KEY, body);

    assertThat(again.results())
        .extracting(LeaveLesson::outcome)
        .containsExactly(LeaveLessonOutcome.DONE, LeaveLessonOutcome.DONE);
    assertThat(again.results().get(0).substitution().id())
        .isEqualTo(first.results().get(0).substitution().id());
    String added = again.results().get(1).substitution().id().value();
    assertThat(to(BIA))
        .extracting(Notification::title, Notification::substitutionId)
        .containsExactly(
            tuple(
                "Indicação para substituir 1 aula",
                first.results().get(0).substitution().id().value()),
            tuple("Indicação para substituir 1 aula", added));
    assertThat(to(BOSS))
        .filteredOn(n -> n.leaveId() != null)
        .extracting(Notification::message)
        .containsExactly("14/10 a 21/10 · 1 aula.", "14/10 a 21/10 · 1 aula.");
  }

  @Test
  void anAdminRecordsOnBehalfAndTheRequesterIsToldOnce() {
    Created created =
        leaves.create(
            AS_DIRECTOR,
            KEY,
            onBehalfOf(
                ANA, WED, NEXT_WED, activity(WED, null, "t1", "t2"), activity(WED, null, "t4")));

    assertThat(created.results())
        .extracting(r -> stored(r).createdBy().id())
        .containsOnly(DIRECTOR.id());
    assertThat(to(ANA))
        .extracting(Notification::type, Notification::title, Notification::message)
        .containsExactly(
            tuple(
                NotificationType.SUBSTITUTION_CREATED_FOR_YOU,
                "Afastamento registrado em seu nome",
                "Dora Diretora · 14/10 a 21/10 · 2 aulas. Toque para ver."));
    assertThat(to(DIRECTOR)).isEmpty();
    assertThat(to(BOSS)).hasSize(1);
  }

  @Test
  void aTeacherOnlyRecordsTheirOwnAbsence() {
    assertThatThrownBy(
            () ->
                leaves.create(
                    AS_BIA, KEY, onBehalfOf(ANA, WED, NEXT_WED, activity(WED, null, "t4"))))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> assertThat(ex.code()).isEqualTo(ProblemCode.FORBIDDEN_REQUESTER));
  }

  @Test
  void checksTheBodyBeforeWritingAnything() {
    assertThat(
            leaves.create(AS_ANA, KEY, leave(WED, "2026-11-12", activity(WED, null, "t4"))).leave())
        .isNotNull();
    String other = "2c5ea4c0-4067-11e9-8bad-9b1deb4d3b7d";
    assertViolations(
        () -> leaves.create(AS_ANA, other, leave(WED, "2026-11-13", activity(WED, null, "t4"))),
        on("end_date", FieldErrorCode.INVALID_VALUE));
    assertViolations(
        () ->
            leaves.create(AS_ANA, other, leave(WED, "2026-10-20", activity(NEXT_WED, null, "t4"))),
        on("lessons[0].substitution_date", FieldErrorCode.INVALID_VALUE));
    assertViolations(
        () -> leaves.create(AS_ANA, other, leave(WED, NEXT_WED, swap(WED, BIA, NEXT_WED))),
        on("lessons[0].class_swap.swap_date", FieldErrorCode.INVALID_VALUE));
    assertViolations(
        () ->
            leaves.create(
                AS_ANA,
                null,
                new NewLeave(
                    null, WED, NEXT_WED, " ", false, List.of(activity(WED, null, "bad/id")))),
        on("Idempotency-Key", FieldErrorCode.REQUIRED),
        on("justification", FieldErrorCode.REQUIRED),
        on("has_activity_declaration", FieldErrorCode.ACTIVITY_DECLARATION_REQUIRED),
        on("lessons[0].time_slot_ids[0]", FieldErrorCode.INVALID_FORMAT));
    assertViolations(
        () -> leaves.create(AS_ANA, other, new NewLeave(null, WED, WED, "x", true, List.of())),
        on("lessons", FieldErrorCode.REQUIRED));
    assertThat(store.all()).hasSize(1);
  }

  @Test
  void theAbsenceStartsTodayOrLaterForAnEligibleRequester() {
    assertThatThrownBy(
            () -> leaves.create(AS_ANA, KEY, leave("2026-10-13", WED, activity(WED, null, "t4"))))
        .isInstanceOfSatisfying(
            DomainException.class, ex -> assertThat(ex.code()).isEqualTo(ProblemCode.DATE_IN_PAST));
    assertThatThrownBy(
            () ->
                leaves.create(
                    AS_DIRECTOR, KEY, onBehalfOf(GONE, WED, NEXT_WED, activity(WED, null, "t4"))))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> assertThat(ex.code()).isEqualTo(ProblemCode.REQUESTER_NOT_ELIGIBLE));
  }

  @Test
  void withNoLessonCreatedThereIsNoAbsenceAndNoNotice() {
    Created created = leaves.create(AS_ANA, KEY, leave(WED, NEXT_WED, activity(WED, BIA, "t3")));

    assertThat(created.leave()).isNull();
    assertThat(created.results().getFirst().problem().code())
        .isEqualTo(ProblemCode.LESSON_NOT_IN_REQUESTER_SCHEDULE);
    assertThat(store.notifications()).isEmpty();
  }

  @Test
  void whatOneLessonThrowsIsThatLessonsResult() {
    CreateSubstitution failing =
        new CreateSubstitution(store, academic, CLOCK) {
          @Override
          LeaveLesson createInLeave(
              CurrentUser actor, LeaveRef leave, String lessonKey, NewSubstitution input) {
            if (input.substitutionDate().equals(NEXT_WED)) {
              throw new IllegalStateException("ABORTED after the retries");
            }
            return super.createInLeave(actor, leave, lessonKey, input);
          }
        };
    CreateLeave withFailure =
        new CreateLeave(store, academic, CLOCK, failing, Executors::newSingleThreadExecutor);

    Created created =
        withFailure.create(
            AS_ANA,
            KEY,
            leave(WED, NEXT_WED, activity(WED, BIA, "t4"), activity(NEXT_WED, BIA, "t4")));

    assertThat(created.results())
        .extracting(LeaveLesson::outcome)
        .containsExactly(LeaveLessonOutcome.DONE, LeaveLessonOutcome.FAILED);
    assertThat(created.results().get(1).problem().code()).isEqualTo(ProblemCode.INTERNAL_ERROR);
  }
}
