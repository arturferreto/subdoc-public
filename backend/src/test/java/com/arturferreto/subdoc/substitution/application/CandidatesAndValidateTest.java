package com.arturferreto.subdoc.substitution.application;

import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.COURSE;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.FIRST;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.FIRST_YEAR;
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
import static org.assertj.core.groups.Tuple.tuple;

import com.arturferreto.subdoc.academic.application.InMemoryAcademicStore;
import com.arturferreto.subdoc.academic.domain.CalendarEvent;
import com.arturferreto.subdoc.academic.domain.CalendarEventId;
import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.shared.domain.Patch;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import com.arturferreto.subdoc.substitution.application.CreateSubstitution.NewSubstitution;
import com.arturferreto.subdoc.substitution.application.ListSubstituteCandidates.Candidate;
import com.arturferreto.subdoc.substitution.application.ListSubstituteCandidates.CandidatesQuery;
import com.arturferreto.subdoc.substitution.application.ValidateSubstitutionDraft.Draft;
import com.arturferreto.subdoc.substitution.application.ValidateSubstitutionDraft.Result;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore.Member;
import com.arturferreto.subdoc.substitution.domain.ConflictCode;
import com.arturferreto.subdoc.substitution.domain.Person;
import com.arturferreto.subdoc.substitution.domain.ScheduleLock;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CandidatesAndValidateTest {

  private static final String WEDNESDAY = "2026-10-14";

  private static final Teacher ANA = teacher("ana", "Ana Lima", Role.TEACHER, 2);
  private static final Teacher BIA = teacher("bia", "Bia Reis", Role.TEACHER, 1);
  private static final Teacher CID = teacher("cid", "Cid Moura", Role.TEACHER, 1);
  private static final Teacher HANA = teacher("hana", "Hana Kim", Role.TEACHER, 0);
  private static final Teacher DORA = teacher("dora", "Dora Diretora", Role.ADMIN, 0);
  private static final Teacher EDU = teacher("edu", "Edu Admin", Role.ADMIN, 1);
  private static final Teacher FE = teacher("fe", "Fê Admin", Role.ADMIN, 1);

  private static final CurrentUser AS_ANA = new CurrentUser(ANA.id(), Role.TEACHER, "ana@x");
  private static final CurrentUser AS_BIA = new CurrentUser(BIA.id(), Role.TEACHER, "bia@x");
  private static final CurrentUser AS_DORA = new CurrentUser(DORA.id(), Role.ADMIN, "dora@x");

  private final InMemoryAcademicStore academic = new InMemoryAcademicStore();
  private final InMemorySubstitutionStore store =
      new InMemorySubstitutionStore(academic::findTeacher);
  private final CreateSubstitution create = new CreateSubstitution(store, academic, CLOCK);
  private final ListSubstituteCandidates candidates =
      new ListSubstituteCandidates(store, academic, CLOCK);
  private final ValidateSubstitutionDraft validate =
      new ValidateSubstitutionDraft(store, academic, CLOCK);

  private static Teacher teacher(String id, String name, Role role, long lessons) {
    return new Teacher(new UserId(id), name, role, true, lessons);
  }

  @BeforeEach
  void seed() {
    academic.add(COURSE);
    academic.add(FIRST_YEAR);
    academic.add(SECOND_YEAR);
    academic.add(PHYSICS);
    academic.add(MATH);
    List.of(PHYSICS_1, MATH_1, PHYSICS_2).forEach(academic::add);
    List.of(FIRST, SECOND, THIRD).forEach(academic::add);
    for (Teacher t : List.of(ANA, BIA, CID, HANA, DORA, EDU, FE)) {
      academic.add(t);
      store.member(
          new Member(
              t.id(), t.name(), t.id().value() + "@x", null, t.role(), t.activeScheduleCount()));
    }
    academic.add(lesson("l1", ANA, PHYSICS_1, SECOND, "WEDNESDAY"));
    academic.add(lesson("l2", BIA, MATH_1, THIRD, "WEDNESDAY"));
    academic.add(lesson("l3", CID, PHYSICS_2, SECOND, "WEDNESDAY"));
    academic.add(lesson("l4", EDU, MATH_1, FIRST, "MONDAY"));
    academic.add(lesson("l5", FE, MATH_1, FIRST, "MONDAY", "2026-01-01", "2026-06-30"));
  }

  private List<Candidate> forAnasLesson() {
    return candidates.list(
        AS_ANA,
        new CandidatesQuery(
            "SUBSTITUTE", null, PHYSICS_1.id().value(), WEDNESDAY, List.of("t2"), null));
  }

  @Test
  void candidatesAreTeachersAndAdminsWithALessonInEffectFreeOnesFirst() {
    store.lock(
        ScheduleLock.forTeacher(HANA.id(), LocalDate.parse(WEDNESDAY))
            .holding(
                SubstitutionFixtures.pending(
                    "s9",
                    new Person(HANA.id(), HANA.name()),
                    SubstitutionFixtures.MATH_2,
                    LocalDate.parse(WEDNESDAY),
                    SubstitutionFixtures.M1)));

    List<Candidate> found = forAnasLesson();

    assertThat(found)
        .extracting(c -> c.member().name(), Candidate::available)
        .containsExactly(
            tuple("Bia Reis", true),
            tuple("Edu Admin", true),
            tuple("Cid Moura", false),
            tuple("Hana Kim", false));
    Candidate cid = found.get(2);
    assertThat(cid.conflict().code()).isEqualTo(ConflictCode.SUBSTITUTE_REGULAR_CLASS_CONFLICT);
    assertThat(cid.conflictItem())
        .containsEntry("subject_name", "Física")
        .containsEntry("class_name", "2º Ano")
        .containsEntry("start_time", "08:20");
    assertThat(found.get(3).conflict().code()).isEqualTo(ConflictCode.SUBSTITUTE_SCHEDULE_CONFLICT);
  }

  @Test
  void aHolidayLeavesEveryTeacherFreeOfRegularLessons() {
    academic.add(
        CalendarEvent.create(
            new CalendarEventId("h"),
            "HOLIDAY",
            WEDNESDAY,
            WEDNESDAY,
            "Feriado",
            null,
            new UserId("seed"),
            SubstitutionFixtures.NOW));

    assertThat(forAnasLesson()).allMatch(Candidate::available);
  }

  @Test
  void aTeacherLooksOnlyForTheirOwnSubstitutesInAKnownMode() {
    assertThatThrownBy(
            () ->
                candidates.list(
                    AS_BIA,
                    new CandidatesQuery(
                        "SUBSTITUTE",
                        ANA.id().value(),
                        PHYSICS_1.id().value(),
                        WEDNESDAY,
                        List.of("t2"),
                        null)))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> assertThat(ex.code()).isEqualTo(ProblemCode.FORBIDDEN_REQUESTER));
    assertThatThrownBy(
            () ->
                candidates.list(
                    AS_ANA,
                    new CandidatesQuery(
                        "ANYONE", null, PHYSICS_1.id().value(), WEDNESDAY, List.of("t2"), null)))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex ->
                assertThat(ex.violations())
                    .extracting(FieldViolation::field, FieldViolation::code)
                    .containsExactly(tuple("mode", FieldErrorCode.INVALID_VALUE)));
    assertThat(
            candidates.list(
                AS_DORA,
                new CandidatesQuery(
                    "SUBSTITUTE",
                    ANA.id().value(),
                    PHYSICS_1.id().value(),
                    WEDNESDAY,
                    List.of("t2"),
                    null)))
        .extracting(c -> c.member().id())
        .doesNotContain(ANA.id());
  }

  @Test
  void validateAnticipatesTheRulesAndTheConflictsWithoutWriting() {
    Substitution existing = create.create(AS_ANA, null, newPhysics());

    Result duplicate =
        validate.validate(AS_ANA, draft(null, WEDNESDAY, List.of("t2"), Patch.absent()));
    Result past =
        validate.validate(AS_ANA, draft(null, "2026-10-07", List.of("t2"), Patch.absent()));
    Result busySubstitute =
        validate.validate(
            AS_ANA, draft(existing.id().value(), null, null, Patch.of(CID.id().value())));

    assertThat(duplicate.valid()).isFalse();
    assertThat(duplicate.conflicts())
        .extracting(c -> c.get("code"))
        .containsExactly("DUPLICATE_SUBSTITUTION");
    assertThat(past.fieldErrors())
        .extracting(FieldViolation::code)
        .contains(FieldErrorCode.DATE_IN_PAST);
    assertThat(busySubstitute.conflicts())
        .extracting(c -> c.get("code"))
        .containsExactly("SUBSTITUTE_REGULAR_CLASS_CONFLICT");
    assertThat(busySubstitute.requiresReconfirmation()).isFalse();
    assertThat(store.all()).hasSize(1);
  }

  @Test
  void validateFlagsAnIneligibleSubstituteAndANewAcceptanceForAConfirmedOne() {
    Substitution created = create.create(AS_ANA, null, newPhysics());
    Substitution confirmed =
        SubstitutionFixtures.inStatus(
            created, SubstitutionStatus.CONFIRMED, new Person(BIA.id(), BIA.name()));
    store.inTransaction(
        tx -> {
          tx.save(confirmed);
          return null;
        });

    Result admin =
        validate.validate(
            AS_ANA, draft(created.id().value(), null, null, Patch.of(DORA.id().value())));
    Result moved =
        validate.validate(AS_ANA, draft(created.id().value(), null, List.of("t2"), Patch.absent()));
    Result again =
        validate.validate(AS_ANA, draft(created.id().value(), "2026-10-21", null, Patch.absent()));

    assertThat(admin.fieldErrors())
        .extracting(FieldViolation::field, FieldViolation::code)
        .containsExactly(tuple("substitute_teacher_id", FieldErrorCode.SUBSTITUTE_NOT_ELIGIBLE));
    assertThat(admin.requiresReconfirmation()).isTrue();
    assertThat(moved.valid()).isTrue();
    assertThat(moved.requiresReconfirmation()).isFalse();
    assertThat(again.requiresReconfirmation()).isTrue();
  }

  @Test
  void aSubstituteWithoutADateHasNothingToCheckYet() {
    Substitution created = create.create(AS_ANA, null, newPhysics());

    Result alone =
        validate.validate(
            AS_ANA,
            new Draft(null, null, null, null, null, null, Patch.of(CID.id().value()), null));
    Result editing =
        validate.validate(
            AS_ANA,
            new Draft(created.id().value(), null, null, null, null, null, Patch.absent(), null));

    assertThat(alone.valid()).isTrue();
    assertThat(editing.valid()).isTrue();
  }

  @Test
  void aTeacherEditingACompletedOneDoesNotGetTheReconfirmation() {
    Substitution created = create.create(AS_ANA, null, newPhysics());
    Substitution completed =
        SubstitutionFixtures.inStatus(
            created, SubstitutionStatus.COMPLETED, new Person(BIA.id(), BIA.name()));
    store.inTransaction(
        tx -> {
          tx.save(completed);
          return null;
        });

    Result byTeacher =
        validate.validate(AS_ANA, draft(created.id().value(), "2026-10-21", null, Patch.absent()));
    Result byAdmin =
        validate.validate(AS_DORA, draft(created.id().value(), "2026-10-21", null, Patch.absent()));

    assertThat(byTeacher.requiresReconfirmation()).isFalse();
    assertThat(byAdmin.requiresReconfirmation()).isTrue();
  }

  @Test
  void validateIsPartialAndChecksOnlyWhatIsFilled() {
    Result empty =
        validate.validate(
            AS_ANA, new Draft(null, null, null, null, null, null, Patch.absent(), null));

    assertThat(empty.valid()).isTrue();
    assertThat(empty.conflicts()).isEmpty();
  }

  private static Draft draft(String id, String date, List<String> slots, Patch<String> substitute) {
    return new Draft(
        id, null, id == null ? PHYSICS_1.id().value() : null, date, slots, null, substitute, null);
  }

  private static NewSubstitution newPhysics() {
    return new NewSubstitution(
        null,
        PHYSICS_1.id().value(),
        WEDNESDAY,
        List.of("t2"),
        "Consulta",
        "ACTIVITY_APPLICATION",
        true,
        null,
        null);
  }
}
