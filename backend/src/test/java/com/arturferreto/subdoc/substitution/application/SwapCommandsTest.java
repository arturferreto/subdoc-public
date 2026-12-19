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
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CAMPUS;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CLOCK;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import com.arturferreto.subdoc.academic.application.InMemoryAcademicStore;
import com.arturferreto.subdoc.academic.domain.CalendarEvent;
import com.arturferreto.subdoc.academic.domain.CalendarEventId;
import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.academic.domain.TeachingSchedule;
import com.arturferreto.subdoc.academic.domain.TimeSlot;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.maintenance.domain.MaintenanceTask;
import com.arturferreto.subdoc.maintenance.domain.Selector;
import com.arturferreto.subdoc.maintenance.domain.Selector.Field;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.shared.domain.Patch;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import com.arturferreto.subdoc.substitution.application.CreateSubstitution.NewSubstitution;
import com.arturferreto.subdoc.substitution.application.CreateSubstitution.SwapInput;
import com.arturferreto.subdoc.substitution.application.ListSubstituteCandidates.Candidate;
import com.arturferreto.subdoc.substitution.application.ListSubstituteCandidates.CandidatesQuery;
import com.arturferreto.subdoc.substitution.application.UpdateSubstitution.SubstitutionPatch;
import com.arturferreto.subdoc.substitution.application.ValidateSubstitutionDraft.Draft;
import com.arturferreto.subdoc.substitution.application.ValidateSubstitutionDraft.Result;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore.Member;
import com.arturferreto.subdoc.substitution.domain.Conflict;
import com.arturferreto.subdoc.substitution.domain.ConflictCode;
import com.arturferreto.subdoc.substitution.domain.LockEntry;
import com.arturferreto.subdoc.substitution.domain.LockRole;
import com.arturferreto.subdoc.substitution.domain.Review;
import com.arturferreto.subdoc.substitution.domain.ReviewReasonCode;
import com.arturferreto.subdoc.substitution.domain.ScheduleSide;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import com.arturferreto.subdoc.substitution.domain.SubstitutionType;
import com.arturferreto.subdoc.substitution.domain.SwapShapePolicy;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SwapCommandsTest {

  private static final String WEDNESDAY = "2026-10-14";
  private static final String FRIDAY = "2026-10-16";
  private static final String KEY = "1b9d6bcd-bbfd-4b2d-9b5d-ab8dfbbd4bed";

  private static final Teacher ANA = teacher("ana", "Ana Lima", Role.TEACHER);
  private static final Teacher BIA = teacher("bia", "Bia Reis", Role.TEACHER);
  private static final Teacher CID = teacher("cid", "Cid Moura", Role.TEACHER);
  private static final Teacher DORA = teacher("dora", "Dora Diretora", Role.ADMIN);

  private static final CurrentUser AS_ANA = new CurrentUser(ANA.id(), Role.TEACHER, "ana@x");
  private static final CurrentUser AS_BIA = new CurrentUser(BIA.id(), Role.TEACHER, "bia@x");
  private static final CurrentUser AS_DORA = new CurrentUser(DORA.id(), Role.ADMIN, "dora@x");

  private static final UserId SEED = new UserId("seed-admin");

  private final InMemoryAcademicStore academic = new InMemoryAcademicStore();
  private final InMemorySubstitutionStore store =
      new InMemorySubstitutionStore(academic::findTeacher);
  private final CreateSubstitution create = new CreateSubstitution(store, academic, CLOCK);
  private final AnswerSubstitution answer = new AnswerSubstitution(store, academic, CLOCK);
  private final CancelSubstitution cancel = new CancelSubstitution(store, CLOCK);
  private final ReopenSubstitution reopen = new ReopenSubstitution(store, academic, CLOCK);
  private final UpdateSubstitution update = new UpdateSubstitution(store, academic, CLOCK);
  private final ListSubstituteCandidates candidates =
      new ListSubstituteCandidates(store, academic, CLOCK);
  private final ValidateSubstitutionDraft validate =
      new ValidateSubstitutionDraft(store, academic, CLOCK);
  private final ReviewSubstitutions review = new ReviewSubstitutions(store, academic, CLOCK);
  private final CascadeDeactivation cascade = new CascadeDeactivation(store, CLOCK);

  private TeachingSchedule anaOnWednesday;
  private TeachingSchedule biaOnFriday;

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
    anaOnWednesday = academic.add(lesson("l1", ANA, PHYSICS_1, SECOND, "WEDNESDAY"));
    biaOnFriday = academic.add(lesson("l2", BIA, MATH_1, FOURTH, "FRIDAY"));
    academic.add(lesson("l3", BIA, MATH_1, THIRD, "WEDNESDAY"));
    academic.add(lesson("l4", CID, PHYSICS_2, THIRD, "FRIDAY"));
  }

  private static NewSubstitution swap(
      String teacherId, String offeringId, String date, String... slots) {
    return swapOn(WEDNESDAY, teacherId, offeringId, date, slots);
  }

  private static NewSubstitution swapOn(
      String original, String teacherId, String offeringId, String date, String... slots) {
    return new NewSubstitution(
        null,
        PHYSICS_1.id().value(),
        original,
        List.of("t2"),
        "Congresso",
        "CLASS_SWAP",
        null,
        null,
        new SwapInput(teacherId, offeringId, date, List.of(slots)));
  }

  private static NewSubstitution withBia() {
    return swap("bia", MATH_1.id().value(), FRIDAY, "t4");
  }

  private List<LockEntry> entries(String lockId, Substitution s) {
    return store.lock(lockId).map(lock -> lock.entries()).orElse(List.of()).stream()
        .filter(entry -> entry.substitutionId().equals(s.id()))
        .toList();
  }

  private static final List<String> SWAP_LOCKS =
      List.of(
          "teacher_ana_" + WEDNESDAY,
          "class_k1_" + WEDNESDAY,
          "teacher_bia_" + WEDNESDAY,
          "teacher_ana_" + FRIDAY,
          "teacher_bia_" + FRIDAY,
          "class_k1_" + FRIDAY);

  @Test
  void row2AnaSwapsWithBiaAndBothSidesAreHeld() {
    Substitution created = create.create(AS_ANA, null, withBia());

    assertThat(created.type()).isEqualTo(SubstitutionType.CLASS_SWAP);
    assertThat(created.status()).isEqualTo(SubstitutionStatus.WAITING_CONFIRMATION);
    assertThat(created.substitute().id()).isEqualTo(BIA.id());
    assertThat(created.classSwap().lesson().subjectName()).isEqualTo("Matemática");
    assertThat(created.classSwap().timeSlots())
        .extracting(s -> s.timeSlotId().value())
        .containsExactly("t4");
    assertThat(SWAP_LOCKS).allMatch(id -> !entries(id, created).isEmpty());
    assertThat(entries("teacher_bia_" + FRIDAY, created))
        .extracting(LockEntry::side, LockEntry::role)
        .containsExactly(tuple(ScheduleSide.SWAP, LockRole.SWAP_ABSENT));
    assertThat(entries("teacher_ana_" + FRIDAY, created))
        .extracting(LockEntry::role)
        .containsExactly(LockRole.SWAP_REQUESTER);
    Substitution onBehalf =
        create.create(
            AS_DORA,
            null,
            new NewSubstitution(
                ANA.id().value(),
                PHYSICS_1.id().value(),
                "2026-10-21",
                List.of("t2"),
                "Congresso",
                "CLASS_SWAP",
                null,
                null,
                new SwapInput("bia", MATH_1.id().value(), "2026-10-23", List.of("t4"))));
    assertThat(onBehalf.createdBy().id()).isEqualTo(DORA.id());
  }

  @Test
  void theSwapSideFollowsM03WithItsRecordsInOneAnswer() {
    assertSwapRules(
        swap("cid", PHYSICS_2.id().value(), FRIDAY, "t3"),
        tuple("class_swap.swap_subject_offering_id", FieldErrorCode.SWAP_DIFFERENT_CLASS));
    assertSwapRules(
        swap("bia", MATH_1.id().value(), "2026-10-20", "t4"),
        tuple("class_swap.swap_subject_offering_id", FieldErrorCode.SWAP_LESSON_NOT_IN_SCHEDULE));
    assertSwapRules(
        swap("bia", MATH_1.id().value(), FRIDAY, "t3", "t4"),
        tuple("class_swap.swap_time_slot_ids", FieldErrorCode.SWAP_TOO_MANY_TIME_SLOTS),
        tuple("class_swap.swap_time_slot_ids", FieldErrorCode.SWAP_LESSON_NOT_IN_SCHEDULE));
  }

  @Test
  void theSwapDateAndTheSwapTeacherAreCheckedBeforeTheRulesOfM03() {
    assertProblem(
        () -> create.create(AS_ANA, null, swap("bia", MATH_1.id().value(), "2026-10-13", "t4")),
        ProblemCode.DATE_IN_PAST,
        "class_swap.swap_date");
    assertProblem(
        () -> create.create(AS_ANA, null, swap("dora", MATH_1.id().value(), FRIDAY, "t4")),
        ProblemCode.SUBSTITUTE_NOT_ELIGIBLE,
        "class_swap.swap_teacher_id");
    academic.add(
        CalendarEvent.create(
            new CalendarEventId("h"), "HOLIDAY", FRIDAY, FRIDAY, "Feriado", null, SEED, NOW));
    assertProblem(
        () -> create.create(AS_ANA, null, withBia()),
        ProblemCode.NON_SCHOOL_DAY,
        "class_swap.swap_date");
  }

  @Test
  void rule1TheRequesterIsNeverTheSwapTeacher() {
    assertThatThrownBy(
            () -> create.create(AS_ANA, null, swap("ana", PHYSICS_1.id().value(), FRIDAY, "t4")))
        .isInstanceOfSatisfying(
            ScheduleConflictException.class,
            ex ->
                assertThat(ex.conflicts())
                    .extracting(Conflict::code)
                    .containsExactly(ConflictCode.REQUESTER_IS_SUBSTITUTE));
  }

  @Test
  void rule7AConflictOnTheSwapSideAnswers409WithSideSwap() {
    create.create(
        AS_BIA,
        null,
        new NewSubstitution(
            null,
            MATH_1.id().value(),
            FRIDAY,
            List.of("t4"),
            "Banca",
            "ACTIVITY_APPLICATION",
            true,
            null,
            null));

    assertThatThrownBy(() -> create.create(AS_ANA, null, withBia()))
        .isInstanceOfSatisfying(
            ScheduleConflictException.class,
            ex ->
                assertThat(ex.conflicts())
                    .extracting(Conflict::code, Conflict::side, Conflict::date)
                    .containsExactly(
                        tuple(
                            ConflictCode.CLASS_SCHEDULE_CONFLICT,
                            ScheduleSide.SWAP,
                            LocalDate.parse(FRIDAY))));
  }

  @Test
  void rule7TheRequesterMustBeFreeToGiveTheirLessonAtTheSwapTime() {
    academic.add(lesson("l5", ANA, PHYSICS_2, FOURTH, "FRIDAY"));

    assertThatThrownBy(() -> create.create(AS_ANA, null, withBia()))
        .isInstanceOfSatisfying(
            ScheduleConflictException.class,
            ex ->
                assertThat(ex.conflicts())
                    .extracting(Conflict::code, Conflict::side, Conflict::teacherId)
                    .containsExactly(
                        tuple(
                            ConflictCode.SUBSTITUTE_REGULAR_CLASS_CONFLICT,
                            ScheduleSide.SWAP,
                            ANA.id())));
  }

  @Test
  void row14TheAcceptanceConfirmsBothSidesAndChecksTheSwapSideAgain() {
    Substitution waiting = create.create(AS_ANA, null, withBia());

    Substitution confirmed = answer.accept(AS_BIA, waiting.id().value(), 1).substitution();

    assertThat(confirmed.status()).isEqualTo(SubstitutionStatus.CONFIRMED);
    assertThat(SWAP_LOCKS)
        .allMatch(id -> entries(id, confirmed).stream().allMatch(LockEntry::confirmed));

    Substitution other =
        create.create(
            AS_ANA, null, swapOn("2026-10-21", "bia", MATH_1.id().value(), "2026-10-23", "t4"));
    academic.add(lesson("l5", ANA, PHYSICS_2, FOURTH, "FRIDAY"));
    assertThatThrownBy(() -> answer.accept(AS_BIA, other.id().value(), 1))
        .isInstanceOfSatisfying(
            ScheduleConflictException.class,
            ex ->
                assertThat(ex.conflicts())
                    .extracting(Conflict::side)
                    .containsExactly(ScheduleSide.SWAP));
  }

  @Test
  void row15TheDeclineUndoesTheSwapSideAndFreesItsTime() {
    Substitution waiting = create.create(AS_ANA, null, withBia());

    Substitution declined =
        answer.decline(AS_BIA, waiting.id().value(), 1, "Tenho banca").substitution();

    assertThat(declined.status()).isEqualTo(SubstitutionStatus.PENDING_SUBSTITUTE);
    assertThat(declined.classSwap()).isNull();
    assertThat(declined.type()).isEqualTo(SubstitutionType.CLASS_SWAP);
    assertThat(entries("teacher_bia_" + FRIDAY, declined)).isEmpty();
    assertThat(entries("class_k1_" + FRIDAY, declined)).isEmpty();
    assertThat(entries("teacher_ana_" + WEDNESDAY, declined)).isNotEmpty();
  }

  @Test
  void row17TheCancellationFreesBothSides() {
    Substitution waiting = create.create(AS_ANA, null, withBia());

    Substitution cancelled = cancel.cancel(AS_ANA, waiting.id().value(), 1, "Congresso adiado");

    assertThat(SWAP_LOCKS).allMatch(id -> entries(id, cancelled).isEmpty());
    assertThat(cancelled.classSwap()).isNotNull();
  }

  @Test
  void row21TheReopeningKeepsTheSwapSideOnlyWhileItPasses() {
    Substitution first = create.create(AS_ANA, null, withBia());
    cancel.cancel(AS_ANA, first.id().value(), 1, "Congresso adiado");

    ReopenSubstitution.Reopened kept = reopen.reopen(AS_ANA, first.id().value(), 2);
    assertThat(kept.substitution().status()).isEqualTo(SubstitutionStatus.WAITING_CONFIRMATION);
    assertThat(kept.substitution().classSwap()).isNotNull();
    assertThat(kept.substituteDropped()).isFalse();
    assertThat(SWAP_LOCKS).allMatch(id -> !entries(id, kept.substitution()).isEmpty());

    cancel.cancel(AS_ANA, first.id().value(), 3, "De novo");
    academic.add(biaOnFriday.edit(Patch.absent(), Patch.absent(), Patch.of(false), SEED, NOW));
    ReopenSubstitution.Reopened dropped = reopen.reopen(AS_ANA, first.id().value(), 4);
    assertThat(dropped.substitution().status()).isEqualTo(SubstitutionStatus.PENDING_SUBSTITUTE);
    assertThat(dropped.substitution().classSwap()).isNull();
    assertThat(dropped.substitution().type()).isEqualTo(SubstitutionType.CLASS_SWAP);
    assertThat(dropped.substituteDropped()).isTrue();
    assertThat(entries("teacher_bia_" + FRIDAY, dropped.substitution())).isEmpty();
  }

  @Test
  void swapCandidatesAreOnlyTheOtherTeachersOfTheClass() {
    LocalDate date = LocalDate.parse(WEDNESDAY);
    LocalDate lastDay = date.plusDays(SwapShapePolicy.MAX_DAYS_AFTER);
    teachesMathematics("edu", "Edu Costa", "TUESDAY", FIRST, null, date.minusDays(1));
    teachesMathematics("eva", "Eva Rocha", "WEDNESDAY", FOURTH, null, date);
    teachesMathematics("hel", "Hel Souza", "TUESDAY", FIRST, lastDay, null);
    teachesMathematics("gil", "Gil Prado", "TUESDAY", SECOND, lastDay.plusDays(1), null);

    List<Candidate> found =
        candidates.list(
            AS_ANA,
            new CandidatesQuery(
                "SWAP", null, PHYSICS_1.id().value(), WEDNESDAY, List.of("t2"), null));

    assertThat(found)
        .extracting(c -> c.member().id().value(), Candidate::available)
        .containsExactly(tuple("bia", true), tuple("eva", true), tuple("hel", true));
  }

  private void teachesMathematics(
      String id, String name, String weekday, TimeSlot slot, LocalDate from, LocalDate until) {
    Teacher t = teacher(id, name, Role.TEACHER);
    academic.add(t);
    store.member(new Member(t.id(), name, id + "@x", null, Role.TEACHER, 1));
    academic.add(
        lesson(
            "l-" + id,
            t,
            MATH_1,
            slot,
            weekday,
            from == null ? null : from.toString(),
            until == null ? null : until.toString()));
  }

  @Test
  void validateChecksBothSidesOfANewSwap() {
    assertThat(validate.validate(AS_ANA, draft(swapOf("bia", "t4"))).valid()).isTrue();

    Result outside = validate.validate(AS_ANA, draft(swapOf("bia", "t3")));
    assertThat(outside.fieldErrors())
        .extracting(FieldViolation::field, FieldViolation::code)
        .containsExactly(
            tuple("class_swap.swap_time_slot_ids", FieldErrorCode.SWAP_LESSON_NOT_IN_SCHEDULE));

    academic.add(lesson("l5", ANA, PHYSICS_2, FOURTH, "FRIDAY"));
    assertThat(validate.validate(AS_ANA, draft(swapOf("bia", "t4"))).conflicts())
        .extracting(c -> c.get("code"), c -> c.get("side"))
        .containsExactly(tuple("SUBSTITUTE_REGULAR_CLASS_CONFLICT", "SWAP"));
    assertThat(validate.validate(AS_ANA, draft(swapOf("ana", "t4"))).conflicts())
        .extracting(c -> c.get("code"))
        .containsExactly("REQUESTER_IS_SUBSTITUTE");
    Draft selfSubstitute =
        new Draft(
            null,
            null,
            PHYSICS_1.id().value(),
            WEDNESDAY,
            List.of("t2"),
            null,
            Patch.of(ANA.id().value()),
            null);
    assertThat(validate.validate(AS_ANA, selfSubstitute).conflicts())
        .extracting(c -> c.get("code"))
        .containsExactly("REQUESTER_IS_SUBSTITUTE");
  }

  @Test
  void row12TheJustificationAloneKeepsTheSwapSide() {
    Substitution waiting = create.create(AS_ANA, null, withBia());
    String id = waiting.id().value();

    Substitution justified =
        update.updateJustification(AS_ANA, id, 1, "Congresso em Porto Alegre", null).substitution();
    assertThat(justified.justification().value()).isEqualTo("Congresso em Porto Alegre");
    assertThat(justified.classSwap()).isEqualTo(waiting.classSwap());
  }

  @Test
  void theSameKeyAnswersTheSameSwapAndRefusesAnotherOne() {
    Substitution first = create.create(AS_ANA, KEY, withBia());

    assertThat(create.create(AS_ANA, KEY, withBia()).id()).isEqualTo(first.id());
    assertThatThrownBy(
            () -> create.create(AS_ANA, KEY, swap("bia", MATH_1.id().value(), "2026-10-23", "t4")))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> assertThat(ex.code()).isEqualTo(ProblemCode.IDEMPOTENCY_KEY_REUSED));
  }

  @Test
  void row3AfterADeclineTheRequesterPicksTheSwapAgain() {
    Substitution waiting = create.create(AS_ANA, null, withBia());
    String id = waiting.id().value();
    answer.decline(AS_BIA, id, 1, "Tenho banca");

    Substitution again =
        update
            .changeSwap(
                AS_ANA,
                id,
                2,
                null,
                new SwapInput("bia", MATH_1.id().value(), "2026-10-23", List.of("t4")))
            .substitution();

    assertThat(again.status()).isEqualTo(SubstitutionStatus.WAITING_CONFIRMATION);
    assertThat(again.classSwap().date()).isEqualTo(LocalDate.parse("2026-10-23"));
    assertThat(entries("teacher_bia_2026-10-23", again))
        .extracting(LockEntry::role)
        .containsExactly(LockRole.SWAP_ABSENT);
    assertThatThrownBy(() -> update.changeSwap(AS_ANA, id, 3, "bia", swapOf("bia", "t4")))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> assertThat(ex.code()).isEqualTo(ProblemCode.VALIDATION_ERROR));
  }

  @Test
  void row4AnotherTeacherOfTheClassTakesTheSwapOver() {
    Teacher edu = teacher("edu", "Edu Costa", Role.TEACHER);
    academic.add(edu);
    store.member(new Member(edu.id(), edu.name(), "edu@x", null, Role.TEACHER, 1));
    academic.add(lesson("l6", edu, MATH_1, THIRD, "THURSDAY"));
    Substitution waiting = create.create(AS_ANA, null, withBia());

    Substitution taken =
        update
            .changeSwap(
                AS_ANA,
                waiting.id().value(),
                1,
                null,
                new SwapInput("edu", MATH_1.id().value(), "2026-10-22", List.of("t3")))
            .substitution();

    assertThat(taken.substitute().id()).isEqualTo(edu.id());
    assertThat(entries("teacher_bia_" + WEDNESDAY, taken)).isEmpty();
    assertThat(entries("teacher_bia_" + FRIDAY, taken)).isEmpty();
    assertThat(entries("teacher_edu_" + WEDNESDAY, taken))
        .extracting(LockEntry::role)
        .containsExactly(LockRole.SUBSTITUTE);
    assertThat(entries("teacher_edu_2026-10-22", taken))
        .extracting(LockEntry::role)
        .containsExactly(LockRole.SWAP_ABSENT);
  }

  @Test
  void row5RemovingTheSwapTeacherFreesTheSwapSide() {
    Substitution waiting = create.create(AS_ANA, null, withBia());

    Substitution removed = update.removeSubstitute(AS_ANA, waiting.id().value(), 1).substitution();

    assertThat(removed.status()).isEqualTo(SubstitutionStatus.PENDING_SUBSTITUTE);
    assertThat(removed.classSwap()).isNull();
    assertThat(removed.type()).isEqualTo(SubstitutionType.CLASS_SWAP);
    assertThat(entries("class_k1_" + FRIDAY, removed)).isEmpty();
    assertThat(entries("teacher_bia_" + WEDNESDAY, removed)).isEmpty();
  }

  @Test
  void row7AnotherSwapLessonOfTheSameTeacherAsksForANewAcceptance() {
    Substitution waiting = create.create(AS_ANA, null, withBia());
    String id = waiting.id().value();
    answer.accept(AS_BIA, id, 1);

    UpdateSubstitution.Updated moved =
        update.update(
            AS_ANA,
            id,
            2,
            patch(
                Patch.absent(),
                Patch.absent(),
                Patch.absent(),
                Patch.absent(),
                Patch.of(new SwapInput("bia", MATH_1.id().value(), "2026-10-23", List.of("t4")))));

    assertThat(moved.requiresReconfirmation()).isTrue();
    assertThat(moved.substitution().status()).isEqualTo(SubstitutionStatus.WAITING_CONFIRMATION);
    assertThat(entries("teacher_bia_" + FRIDAY, moved.substitution())).isEmpty();
    assertThat(entries("teacher_bia_2026-10-23", moved.substitution()))
        .extracting(LockEntry::confirmed)
        .containsExactly(false);
  }

  @Test
  void m5_3MovingTheOriginalLessonPastTheSwapLessonIsRefused() {
    Substitution waiting = create.create(AS_ANA, null, withBia());
    String id = waiting.id().value();

    assertThatThrownBy(
            () ->
                update.update(
                    AS_ANA,
                    id,
                    1,
                    patch(
                        Patch.of("2026-10-21"),
                        Patch.absent(),
                        Patch.absent(),
                        Patch.absent(),
                        Patch.absent())))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> {
              assertThat(ex.code()).isEqualTo(ProblemCode.SWAP_RULE_VIOLATION);
              assertThat(ex.violations())
                  .extracting(FieldViolation::code)
                  .containsExactly(FieldErrorCode.SWAP_DATE_BEFORE_ORIGINAL);
            });
    Substitution both =
        update
            .update(
                AS_ANA,
                id,
                1,
                patch(
                    Patch.of("2026-10-21"),
                    Patch.absent(),
                    Patch.absent(),
                    Patch.absent(),
                    Patch.of(
                        new SwapInput("bia", MATH_1.id().value(), "2026-10-23", List.of("t4")))))
            .substitution();
    assertThat(both.date()).isEqualTo(LocalDate.parse("2026-10-21"));
    assertThat(both.classSwap().date()).isEqualTo(LocalDate.parse("2026-10-23"));
  }

  @Test
  void rows8And9TheModalityChangesBothWays() {
    Substitution waiting = create.create(AS_ANA, null, withBia());
    String id = waiting.id().value();

    Substitution activity =
        update
            .update(
                AS_ANA,
                id,
                1,
                patch(
                    Patch.absent(),
                    Patch.of("ACTIVITY_APPLICATION"),
                    Patch.of(true),
                    Patch.absent(),
                    Patch.absent()))
            .substitution();
    assertThat(activity.type()).isEqualTo(SubstitutionType.ACTIVITY_APPLICATION);
    assertThat(activity.substitute().id()).isEqualTo(BIA.id());
    assertThat(activity.classSwap()).isNull();
    assertThat(entries("class_k1_" + FRIDAY, activity)).isEmpty();
    assertThat(entries("teacher_bia_" + WEDNESDAY, activity))
        .extracting(LockEntry::subjectOfferingId)
        .containsExactly(PHYSICS_1.id());

    Substitution swapAgain =
        update
            .update(
                AS_ANA,
                id,
                2,
                patch(
                    Patch.absent(),
                    Patch.of("CLASS_SWAP"),
                    Patch.absent(),
                    Patch.absent(),
                    Patch.of(swapOf("bia", "t4"))))
            .substitution();
    assertThat(swapAgain.type()).isEqualTo(SubstitutionType.CLASS_SWAP);
    assertThat(swapAgain.activityDeclaredById()).isNull();
    assertThat(entries("teacher_bia_" + FRIDAY, swapAgain))
        .extracting(LockEntry::role)
        .containsExactly(LockRole.SWAP_ABSENT);
    assertThatThrownBy(
            () ->
                update.update(
                    AS_ANA,
                    id,
                    3,
                    patch(
                        Patch.absent(),
                        Patch.absent(),
                        Patch.absent(),
                        Patch.of("bia"),
                        Patch.absent())))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex ->
                assertThat(ex.violations())
                    .extracting(FieldViolation::field)
                    .containsExactly("substitute_teacher_id"));
  }

  @Test
  void rule7AnEditedSwapSideIsCheckedAgain() {
    Substitution waiting = create.create(AS_ANA, null, withBia());
    academic.add(lesson("l5", ANA, PHYSICS_2, FOURTH, "FRIDAY"));

    assertThatThrownBy(
            () ->
                update.update(
                    AS_ANA,
                    waiting.id().value(),
                    1,
                    patch(
                        Patch.absent(),
                        Patch.absent(),
                        Patch.absent(),
                        Patch.absent(),
                        Patch.of(
                            new SwapInput(
                                "bia", MATH_1.id().value(), "2026-10-23", List.of("t4"))))))
        .isInstanceOfSatisfying(
            ScheduleConflictException.class,
            ex ->
                assertThat(ex.conflicts())
                    .extracting(Conflict::code, Conflict::side)
                    .containsExactly(
                        tuple(ConflictCode.SUBSTITUTE_REGULAR_CLASS_CONFLICT, ScheduleSide.SWAP)));
  }

  @Test
  void validateLaysAnEditOverTheSwap() {
    Substitution waiting = create.create(AS_ANA, null, withBia());
    String id = waiting.id().value();
    answer.accept(AS_BIA, id, 1);

    Result later =
        validate.validate(
            AS_ANA,
            new Draft(
                id,
                null,
                null,
                null,
                null,
                null,
                Patch.absent(),
                new SwapInput("bia", MATH_1.id().value(), "2026-10-23", List.of("t4"))));
    assertThat(later.valid()).isTrue();
    assertThat(later.requiresReconfirmation()).isTrue();
    Result backwards =
        validate.validate(
            AS_ANA, new Draft(id, null, null, "2026-10-21", null, null, Patch.absent(), null));
    assertThat(backwards.fieldErrors())
        .extracting(FieldViolation::code)
        .containsExactly(FieldErrorCode.SWAP_DATE_BEFORE_ORIGINAL);
  }

  @Test
  void m5_4TheSwapSideIsRevalidatedWithItsSide() {
    Substitution waiting = create.create(AS_ANA, null, withBia());
    academic.add(lesson("l5", ANA, PHYSICS_2, FOURTH, "FRIDAY"));

    assertThat(
            review.process(
                task(
                    Selector.where(Field.PARTICIPANT, ANA.id().value())
                        .and(Field.WEEKDAY, "FRIDAY"))))
        .isEqualTo(1);
    Review flagged = store.find(waiting.id()).orElseThrow().review();
    assertThat(flagged.reason()).isEqualTo(ReviewReasonCode.SUBSTITUTE_REGULAR_CLASS_CONFLICT);
    assertThat(flagged.side()).isEqualTo(ScheduleSide.SWAP);
  }

  @Test
  void m5_4TheSwapLessonThatLeavesTheTimetableHasItsOwnReason() {
    Substitution waiting = create.create(AS_ANA, null, withBia());
    academic.add(biaOnFriday.edit(Patch.absent(), Patch.absent(), Patch.of(false), SEED, NOW));

    review.process(task(Selector.where(Field.PARTICIPANT, BIA.id().value())));

    assertThat(store.find(waiting.id()).orElseThrow().review())
        .isEqualTo(
            new Review(ReviewReasonCode.SWAP_LESSON_NOT_IN_SCHEDULE, ScheduleSide.SWAP, NOW));
  }

  @Test
  void m5_4OnlyTheSideStillAheadIsChecked() {
    create.create(AS_ANA, null, withBia());
    ReviewSubstitutions onThursday =
        new ReviewSubstitutions(
            store, academic, Clock.fixed(Instant.parse("2026-10-15T13:00:00Z"), CAMPUS));

    academic.add(anaOnWednesday.edit(Patch.absent(), Patch.absent(), Patch.of(false), SEED, NOW));
    assertThat(onThursday.process(task(Selector.where(Field.PARTICIPANT, ANA.id().value()))))
        .isZero();
    academic.add(biaOnFriday.edit(Patch.absent(), Patch.absent(), Patch.of(false), SEED, NOW));
    assertThat(onThursday.process(task(Selector.where(Field.PARTICIPANT, BIA.id().value()))))
        .isEqualTo(1);
  }

  @Test
  void theHalfDoneSwapStaysWithABadgeForTheAdmins() {
    Substitution waiting = create.create(AS_ANA, null, withBia());
    answer.accept(AS_BIA, waiting.id().value(), 1);

    cascade.process(MaintenanceTask.cascade(BIA.id(), DORA.id(), NOW));

    Substitution kept = store.find(waiting.id()).orElseThrow();
    assertThat(kept.status()).isEqualTo(SubstitutionStatus.CONFIRMED);
    assertThat(kept.classSwap()).isNotNull();
    assertThat(kept.review())
        .isEqualTo(new Review(ReviewReasonCode.PARTICIPANT_DEACTIVATED, ScheduleSide.SWAP, NOW));
    review.process(task(Selector.where(Field.PARTICIPANT, ANA.id().value())));
    assertThat(store.find(waiting.id()).orElseThrow().review()).isEqualTo(kept.review());
    academic.add(new Teacher(BIA.id(), BIA.name(), Role.TEACHER, false, 1));
    Substitution justified =
        update
            .updateJustification(AS_ANA, waiting.id().value(), 2, "Congresso adiado", null)
            .substitution();
    assertThat(justified.review()).isEqualTo(kept.review());
  }

  @Test
  void validateAsksForTheSwapSideOfAnActivityThatBecomesASwap() {
    Substitution activity =
        create.create(
            AS_ANA,
            null,
            new NewSubstitution(
                null,
                PHYSICS_1.id().value(),
                WEDNESDAY,
                List.of("t2"),
                "Congresso",
                "ACTIVITY_APPLICATION",
                true,
                null,
                null));

    Result result =
        validate.validate(
            AS_ANA,
            new Draft(
                activity.id().value(), null, null, null, null, "CLASS_SWAP", Patch.absent(), null));

    assertThat(result.fieldErrors())
        .extracting(FieldViolation::field, FieldViolation::code)
        .containsExactly(tuple("class_swap", FieldErrorCode.REQUIRED));
  }

  @Test
  void row27ASwapThatHasNotStartedLosesItsDeactivatedSwapTeacher() {
    Substitution nextWeek =
        create.create(
            AS_ANA, null, swapOn("2026-10-21", "bia", MATH_1.id().value(), "2026-10-23", "t4"));

    cascade.process(MaintenanceTask.cascade(BIA.id(), DORA.id(), NOW));

    Substitution left = store.find(nextWeek.id()).orElseThrow();
    assertThat(left.status()).isEqualTo(SubstitutionStatus.PENDING_SUBSTITUTE);
    assertThat(left.classSwap()).isNull();
    assertThat(entries("teacher_bia_2026-10-23", left)).isEmpty();
  }

  private static MaintenanceTask task(Selector... selectors) {
    return MaintenanceTask.revalidation(List.of(selectors), DORA.id(), NOW);
  }

  private static SubstitutionPatch patch(
      Patch<String> date,
      Patch<String> type,
      Patch<Boolean> declared,
      Patch<String> substitute,
      Patch<SwapInput> swap) {
    return new SubstitutionPatch(
        Patch.absent(), date, Patch.absent(), Patch.absent(), declared, type, substitute, swap);
  }

  private static SwapInput swapOf(String teacherId, String slot) {
    return new SwapInput(teacherId, MATH_1.id().value(), FRIDAY, List.of(slot));
  }

  private static Draft draft(SwapInput swap) {
    return new Draft(
        null,
        null,
        PHYSICS_1.id().value(),
        WEDNESDAY,
        List.of("t2"),
        "CLASS_SWAP",
        Patch.absent(),
        swap);
  }

  private void assertSwapRules(NewSubstitution request, Tuple... expected) {
    assertThatThrownBy(() -> create.create(AS_ANA, null, request))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> {
              assertThat(ex.code()).isEqualTo(ProblemCode.SWAP_RULE_VIOLATION);
              assertThat(ex.violations())
                  .extracting(FieldViolation::field, FieldViolation::code)
                  .containsExactlyInAnyOrder(expected);
            });
  }

  private static void assertProblem(ThrowingCallable call, ProblemCode code, String field) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> {
              assertThat(ex.code()).isEqualTo(code);
              assertThat(ex.violations()).extracting(FieldViolation::field).containsExactly(field);
            });
  }
}
