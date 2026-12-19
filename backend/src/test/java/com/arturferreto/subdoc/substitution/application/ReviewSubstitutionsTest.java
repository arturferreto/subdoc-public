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
import com.arturferreto.subdoc.academic.domain.CalendarEvent;
import com.arturferreto.subdoc.academic.domain.CalendarEventId;
import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.academic.domain.TeachingSchedule;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.maintenance.domain.MaintenanceTask;
import com.arturferreto.subdoc.maintenance.domain.Selector;
import com.arturferreto.subdoc.maintenance.domain.Selector.Field;
import com.arturferreto.subdoc.shared.domain.Patch;
import com.arturferreto.subdoc.substitution.application.CreateSubstitution.NewSubstitution;
import com.arturferreto.subdoc.substitution.application.UpdateSubstitution.SubstitutionPatch;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionTransaction;
import com.arturferreto.subdoc.substitution.domain.Review;
import com.arturferreto.subdoc.substitution.domain.ReviewReasonCode;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionEventType;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Function;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class ReviewSubstitutionsTest {

  private static final String WEDNESDAY = "2026-10-14";
  private static final String NEXT_WEDNESDAY = "2026-10-21";

  private static final Teacher ANA = teacher("ana", "Ana Lima", Role.TEACHER);
  private static final Teacher BIA = teacher("bia", "Bia Reis", Role.TEACHER);
  private static final Teacher CID = teacher("cid", "Cid Moura", Role.TEACHER);
  private static final Teacher DORA = teacher("dora", "Dora Diretora", Role.ADMIN);
  private static final CurrentUser AS_ANA = new CurrentUser(ANA.id(), Role.TEACHER, "ana@x");

  private static final TeachingSchedule ANAS_LESSON =
      lesson("l1", ANA, PHYSICS_1, SECOND, "WEDNESDAY");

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
  private final ReviewSubstitutions review = new ReviewSubstitutions(store, academic, CLOCK);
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
    academic.add(ANAS_LESSON);
  }

  private Substitution anaWithBia() {
    return anaWithBia(WEDNESDAY);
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

  private static MaintenanceTask task(Selector... selectors) {
    return MaintenanceTask.revalidation(List.of(selectors), DORA.id(), NOW);
  }

  private Substitution reloaded(Substitution s) {
    return store.find(s.id()).orElseThrow();
  }

  @Test
  void row24ALessonOfTheSubstituteAtThatTimeFlagsItAndChangesNothingElse() {
    Substitution created = anaWithBia();
    TeachingSchedule biasLesson = academic.add(lesson("l2", BIA, PHYSICS_2, SECOND, "WEDNESDAY"));
    MaintenanceTask task =
        task(
            Selector.where(Field.PARTICIPANT, BIA.id().value()).and(Field.WEEKDAY, "WEDNESDAY"),
            Selector.where(Field.CLASS, biasLesson.classId().value())
                .and(Field.WEEKDAY, "WEDNESDAY"));

    assertThat(review.process(task)).isEqualTo(1);

    Substitution flagged = reloaded(created);
    assertThat(flagged.review())
        .isEqualTo(new Review(ReviewReasonCode.SUBSTITUTE_REGULAR_CLASS_CONFLICT, NOW));
    assertThat(flagged.status()).isEqualTo(SubstitutionStatus.WAITING_CONFIRMATION);
    assertThat(flagged.version()).isEqualTo(created.version());
    assertThat(store.lock("teacher_bia_" + WEDNESDAY).orElseThrow().entries())
        .isEqualTo(
            created.lockEntries().stream().filter(e -> e.teacherId().equals(BIA.id())).toList());
    assertThat(store.events().getLast().type()).isEqualTo(SubstitutionEventType.REVIEW_REQUIRED);
    assertThat(store.tasks()).containsExactly(task.done(1));
    assertThat(store.lastNotified()).containsExactly("ana REVIEW_REQUIRED", "bia REVIEW_REQUIRED");
    int events = store.events().size();
    int dispatched = store.dispatched().size();
    assertThat(review.process(task)).isZero();
    assertThat(store.events()).hasSize(events);
    assertThat(store.dispatched()).hasSize(dispatched);
  }

  @Test
  void row25ARevalidationThatPassesAgainClearsTheBadge() {
    Substitution created = anaWithBia();
    TeachingSchedule biasLesson = academic.add(lesson("l2", BIA, PHYSICS_2, SECOND, "WEDNESDAY"));
    MaintenanceTask task = task(Selector.where(Field.PARTICIPANT, BIA.id().value()));
    review.process(task);

    academic.add(biasLesson.edit(Patch.absent(), Patch.absent(), Patch.of(false), DORA.id(), NOW));
    review.process(task);

    assertThat(reloaded(created).review()).isNull();
    assertThat(store.events().getLast().type()).isEqualTo(SubstitutionEventType.REVIEW_RESOLVED);
  }

  @Test
  void aHolidayAndTheRequestersLessonGoneGiveTheirReasons() {
    Substitution created = anaWithBia();
    LocalDate date = LocalDate.parse(WEDNESDAY);

    academic.add(ANAS_LESSON.edit(Patch.absent(), Patch.absent(), Patch.of(false), DORA.id(), NOW));
    review.process(task(Selector.where(Field.PARTICIPANT, ANA.id().value())));
    assertThat(reloaded(created).review().reason())
        .isEqualTo(ReviewReasonCode.LESSON_NOT_IN_REQUESTER_SCHEDULE);

    academic.add(
        CalendarEvent.create(
            new CalendarEventId("e1"),
            "HOLIDAY",
            WEDNESDAY,
            WEDNESDAY,
            "Feriado",
            null,
            DORA.id(),
            NOW));
    review.process(task(Selector.between(date, date)));
    assertThat(reloaded(created).review().reason()).isEqualTo(ReviewReasonCode.NON_SCHOOL_DAY);
  }

  @Test
  void p40ADeactivatedClassGivesInactiveReferenceAndCancelsNothing() {
    Substitution created = anaWithBia();
    Selector usingTheClass = Selector.where(Field.CLASS, FIRST_YEAR.id().value());
    assertThat(review.count(List.of(usingTheClass))).isEqualTo(1);

    academic.add(
        FIRST_YEAR.edit(
            Patch.absent(), Patch.absent(), Patch.absent(), Patch.of(false), DORA.id(), NOW));
    assertThat(review.process(task(usingTheClass))).isEqualTo(1);
    assertThat(reloaded(created).review().reason()).isEqualTo(ReviewReasonCode.INACTIVE_REFERENCE);
    assertThat(reloaded(created).status()).isEqualTo(SubstitutionStatus.WAITING_CONFIRMATION);

    academic.add(FIRST_YEAR);
    review.process(task(usingTheClass));
    assertThat(reloaded(created).review()).isNull();
  }

  @Test
  void row6AnEditThatLeavesTheCauseInPlaceKeepsTheBadge() {
    String id = anaWithBia().id().value();
    academic.add(
        FIRST_YEAR.edit(
            Patch.absent(), Patch.absent(), Patch.absent(), Patch.of(false), DORA.id(), NOW));
    review.process(task(Selector.where(Field.CLASS, FIRST_YEAR.id().value())));

    update.update(AS_ANA, id, 1, movedTo(NEXT_WEDNESDAY));
    update.removeSubstitute(AS_ANA, id, 2);
    update.updateJustification(AS_ANA, id, 3, "Consulta remarcada", true);

    Substitution edited = store.find(new SubstitutionId(id)).orElseThrow();
    assertThat(edited.version()).isEqualTo(4);
    assertThat(edited.review().reason()).isEqualTo(ReviewReasonCode.INACTIVE_REFERENCE);
  }

  @Test
  void row6AnEditClearsTheBadgeOnlyOnceTheResultPasses() {
    String id = anaWithBia().id().value();
    academic.add(ANAS_LESSON.edit(Patch.absent(), Patch.absent(), Patch.of(false), DORA.id(), NOW));
    review.process(task(Selector.where(Field.PARTICIPANT, ANA.id().value())));

    update.changeSubstitute(AS_ANA, id, 1, CID.id().value(), true);
    assertThat(store.find(new SubstitutionId(id)).orElseThrow().review().reason())
        .isEqualTo(ReviewReasonCode.LESSON_NOT_IN_REQUESTER_SCHEDULE);

    academic.add(ANAS_LESSON);
    update.updateJustification(AS_ANA, id, 2, "Consulta remarcada", true);

    assertThat(store.find(new SubstitutionId(id)).orElseThrow().review()).isNull();
    assertThat(store.events().getLast().type()).isEqualTo(SubstitutionEventType.REVIEW_RESOLVED);
  }

  @Test
  void row6AnEditOfOneAlreadyPastKeepsTheBadgeAsItIs() {
    String id = anaWithBia().id().value();
    academic.add(ANAS_LESSON.edit(Patch.absent(), Patch.absent(), Patch.of(false), DORA.id(), NOW));
    review.process(task(Selector.where(Field.PARTICIPANT, ANA.id().value())));
    academic.add(ANAS_LESSON);

    new UpdateSubstitution(store, academic, Clock.offset(CLOCK, Duration.ofDays(7)))
        .updateJustification(AS_ANA, id, 1, "Consulta remarcada", true);

    assertThat(store.find(new SubstitutionId(id)).orElseThrow().review().reason())
        .isEqualTo(ReviewReasonCode.LESSON_NOT_IN_REQUESTER_SCHEDULE);
  }

  @Test
  void row6MovingAwayFromTheHolidayClearsTheBadge() {
    String id = anaWithBia().id().value();
    academic.add(
        CalendarEvent.create(
            new CalendarEventId("e1"),
            "HOLIDAY",
            WEDNESDAY,
            WEDNESDAY,
            "Feriado",
            null,
            DORA.id(),
            NOW));
    LocalDate holiday = LocalDate.parse(WEDNESDAY);
    review.process(task(Selector.between(holiday, holiday)));

    update.update(AS_ANA, id, 1, movedTo(NEXT_WEDNESDAY));

    assertThat(store.find(new SubstitutionId(id)).orElseThrow().review()).isNull();
  }

  private static SubstitutionPatch movedTo(String date) {
    return new SubstitutionPatch(
        Patch.absent(),
        Patch.of(date),
        Patch.absent(),
        Patch.absent(),
        Patch.of(true),
        Patch.absent(),
        Patch.absent(),
        Patch.absent());
  }

  @Test
  void onlyTheOpenSubstitutionsTheTaskSelectsFromTodayOnAreRevalidated() {
    Substitution created = anaWithBia();
    academic.add(lesson("l2", BIA, PHYSICS_2, SECOND, "WEDNESDAY"));
    LocalDate yesterday = LocalDate.parse(WEDNESDAY).minusDays(1);

    assertThat(review.process(task(Selector.where(Field.PARTICIPANT, CID.id().value())))).isZero();
    assertThat(review.process(task(Selector.between(yesterday.minusDays(7), yesterday)))).isZero();
    new CancelSubstitution(store, CLOCK).cancel(AS_ANA, created.id().value(), 1, "Não preciso");
    assertThat(review.process(task(Selector.where(Field.PARTICIPANT, BIA.id().value())))).isZero();

    assertThat(reloaded(created).review()).isNull();
  }

  @Test
  void oneSubstitutionThatFailsDoesNotHoldBackTheOthersAndTheTaskStaysPending() {
    Substitution first = anaWithBia(WEDNESDAY);
    Substitution second = anaWithBia(NEXT_WEDNESDAY);
    academic.add(lesson("l2", BIA, PHYSICS_2, SECOND, "WEDNESDAY"));
    failures.set(1);

    assertThat(review.process(task(Selector.where(Field.PARTICIPANT, BIA.id().value()))))
        .isEqualTo(1);

    assertThat(List.of(reloaded(first), reloaded(second)))
        .filteredOn(s -> s.review() != null)
        .hasSize(1);
    assertThat(store.tasks()).isEmpty();
  }

  @Test
  void whatDoesNotFitInTheBudgetStaysPendingForTheTick() {
    Substitution created = anaWithBia();
    academic.add(lesson("l2", BIA, PHYSICS_2, SECOND, "WEDNESDAY"));

    assertThat(
            review.process(
                task(Selector.where(Field.PARTICIPANT, BIA.id().value())), Duration.ZERO))
        .isEqualTo(new ReviewSubstitutions.Outcome(0, false));

    assertThat(reloaded(created).review()).isNull();
    assertThat(store.tasks()).isEmpty();
  }
}
