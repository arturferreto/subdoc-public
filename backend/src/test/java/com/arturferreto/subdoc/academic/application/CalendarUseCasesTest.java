package com.arturferreto.subdoc.academic.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arturferreto.subdoc.academic.application.ManageAcademicTerms.AcademicTermPatch;
import com.arturferreto.subdoc.academic.application.ManageAcademicTerms.NewAcademicTerm;
import com.arturferreto.subdoc.academic.application.ManageCalendarEvents.CalendarEventPatch;
import com.arturferreto.subdoc.academic.application.ManageCalendarEvents.EventChange;
import com.arturferreto.subdoc.academic.application.ManageCalendarEvents.NewCalendarEvent;
import com.arturferreto.subdoc.academic.application.ManageTimeSlots.NewTimeSlot;
import com.arturferreto.subdoc.academic.application.ManageTimeSlots.TimeSlotEdit;
import com.arturferreto.subdoc.academic.application.ManageTimeSlots.TimeSlotPatch;
import com.arturferreto.subdoc.academic.domain.AcademicTerm;
import com.arturferreto.subdoc.academic.domain.AcademicTermId;
import com.arturferreto.subdoc.academic.domain.RecordKind;
import com.arturferreto.subdoc.academic.domain.TimeSlot;
import com.arturferreto.subdoc.academic.domain.UniqueKey;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.maintenance.domain.Selector;
import com.arturferreto.subdoc.maintenance.domain.Selector.Field;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.Patch;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class CalendarUseCasesTest {

  private static final Instant NOW = Instant.parse("2026-10-14T12:00:00Z");
  private static final CurrentUser ADMIN =
      new CurrentUser(new UserId("adm"), Role.ADMIN, "adm@school.example");

  private final InMemoryAcademicStore store = new InMemoryAcademicStore();
  private final Clock clock = Clock.fixed(NOW, ZoneId.of("UTC"));
  private final ManageTimeSlots timeSlots =
      new ManageTimeSlots(store, FixedSubstitutionReferences.NONE, clock);
  private final ManageAcademicTerms terms = new ManageAcademicTerms(store, clock);
  private final ManageCalendarEvents events =
      new ManageCalendarEvents(store, FixedSubstitutionReferences.NONE, clock);

  @Test
  void shiftStartAndEndAreUniqueCountingInactiveTimeSlots() {
    TimeSlot first = timeSlots.create(ADMIN, slot("1º período", "07:30", "08:20"));
    timeSlots.update(ADMIN, first.id(), 1, activePatch(false));

    assertCode(
        () -> timeSlots.create(ADMIN, slot("Primeiro", "07:30", "08:20")),
        ProblemCode.DUPLICATE_RESOURCE);
    assertThat(
            timeSlots
                .create(ADMIN, new NewTimeSlot("1º período", "AFTERNOON", "07:30", "08:20", 1))
                .shift()
                .name())
        .isEqualTo("AFTERNOON");
  }

  @Test
  void newTimesOnAnUnusedTimeSlotEditItInPlace() {
    TimeSlot first = timeSlots.create(ADMIN, slot("1º período", "07:30", "08:20"));

    TimeSlotEdit edit = timeSlots.update(ADMIN, first.id(), 1, timesPatch("07:40", "08:30"));

    assertThat(edit.newVersion()).isFalse();
    assertThat(edit.timeSlot().id()).isEqualTo(first.id());
    assertThat(edit.timeSlot().audit().version()).isEqualTo(2);
    assertThat(store.keys())
        .containsKey(UniqueKey.timeSlot(first.shift(), edit.timeSlot().range()))
        .doesNotContainKey(first.uniqueKey());
  }

  @Test
  void newTimesOnATimeSlotOfTheTimetableMakeANewVersion() {
    TimeSlot first = timeSlots.create(ADMIN, slot("1º período", "07:30", "08:20"));
    store.useInTimetable(first.id());

    TimeSlotEdit edit = timeSlots.update(ADMIN, first.id(), 1, timesPatch("07:40", "08:30"));

    assertThat(edit.newVersion()).isTrue();
    TimeSlot version = edit.timeSlot();
    assertThat(version.id()).isNotEqualTo(first.id());
    assertThat(version.name()).isEqualTo("1º período");
    assertThat(version.range().start()).isEqualTo(LocalTime.of(7, 40));
    assertThat(version.audit().version()).isEqualTo(1);
    TimeSlot old = store.timeSlots().get(first.id());
    assertThat(old.active()).isFalse();
    assertThat(old.range()).isEqualTo(first.range());
    assertThat(store.keys())
        .containsEntry(first.uniqueKey(), first.id().value())
        .containsEntry(version.uniqueKey(), version.id().value());
  }

  @Test
  void aTimeSlotUsedByASubstitutionAlsoMakesANewVersion() {
    ManageTimeSlots used =
        new ManageTimeSlots(store, new FixedSubstitutionReferences(1, true), clock);
    TimeSlot first = used.create(ADMIN, slot("1º período", "07:30", "08:20"));

    assertThat(used.update(ADMIN, first.id(), 1, timesPatch("07:40", "08:30")).newVersion())
        .isTrue();
    assertThat(store.tasks())
        .singleElement()
        .satisfies(
            task ->
                assertThat(task.selectors())
                    .containsExactly(Selector.where(Field.TIME_SLOT, first.id().value())));
  }

  @Test
  void nameAndOrderOfAUsedTimeSlotAreEditedInPlace() {
    TimeSlot first = timeSlots.create(ADMIN, slot("1º período", "07:30", "08:20"));
    store.useInTimetable(first.id());

    TimeSlotEdit edit =
        timeSlots.update(
            ADMIN,
            first.id(),
            1,
            new TimeSlotPatch(
                Patch.of("Primeiro"),
                Patch.absent(),
                Patch.absent(),
                Patch.absent(),
                Patch.of(3),
                Patch.absent()));

    assertThat(edit.newVersion()).isFalse();
    assertThat(edit.timeSlot().name()).isEqualTo("Primeiro");
    assertThat(edit.timeSlot().order()).isEqualTo(3);
  }

  @Test
  void aNewVersionCannotTakeTheTimesOfAnotherTimeSlot() {
    TimeSlot first = timeSlots.create(ADMIN, slot("1º período", "07:30", "08:20"));
    timeSlots.create(ADMIN, slot("2º período", "08:20", "09:10"));
    store.useInTimetable(first.id());

    assertCode(
        () -> timeSlots.update(ADMIN, first.id(), 1, timesPatch("08:20", "09:10")),
        ProblemCode.DUPLICATE_RESOURCE);
    assertThat(store.timeSlots().get(first.id()).active()).isTrue();
  }

  @Test
  void theTimeSlotHasADeactivationImpact() {
    TimeSlot first = timeSlots.create(ADMIN, slot("1º período", "07:30", "08:20"));
    GetRecordDeactivationImpact impact =
        new GetRecordDeactivationImpact(store, FixedSubstitutionReferences.NONE);

    assertThat(impact.futureSubstitutionsCount(RecordKind.TIME_SLOT, first.id().value())).isZero();
  }

  @Test
  void twoTermsPerYearWithoutOverlap() {
    AcademicTerm first =
        terms.create(ADMIN, new NewAcademicTerm(2026, 1, "2026-02-23", "2026-07-10"));
    AcademicTerm second =
        terms.create(ADMIN, new NewAcademicTerm(2026, 2, "2026-07-27", "2026-12-18"));

    assertThat(first.id()).isEqualTo(new AcademicTermId("2026_1"));
    assertThat(store.academicTerm(second.id())).contains(second);
    assertCode(
        () -> terms.create(ADMIN, new NewAcademicTerm(2026, 2, "2026-08-01", "2026-12-01")),
        ProblemCode.DUPLICATE_RESOURCE);
    assertCode(
        () ->
            terms.update(
                ADMIN,
                first.id(),
                1,
                new AcademicTermPatch(Patch.absent(), Patch.of("2026-08-01"), Patch.absent())),
        ProblemCode.ACADEMIC_TERM_CONFLICT);

    terms.update(
        ADMIN,
        second.id(),
        1,
        new AcademicTermPatch(Patch.absent(), Patch.of("2027-01-15"), Patch.absent()));
    assertCode(
        () -> terms.create(ADMIN, new NewAcademicTerm(2027, 1, "2027-01-04", "2027-06-30")),
        ProblemCode.ACADEMIC_TERM_CONFLICT);
    assertThat(
            terms.create(ADMIN, new NewAcademicTerm(2027, 1, "2027-02-01", "2027-06-30")).active())
        .isTrue();
  }

  @Test
  void anInactiveTermIsRegisteredAgainWithNewDates() {
    AcademicTerm first =
        terms.create(ADMIN, new NewAcademicTerm(2026, 1, "2026-02-23", "2026-07-10"));
    terms.update(
        ADMIN,
        first.id(),
        1,
        new AcademicTermPatch(Patch.absent(), Patch.absent(), Patch.of(false)));

    AcademicTerm again =
        terms.create(ADMIN, new NewAcademicTerm(2026, 1, "2026-03-02", "2026-07-03"));

    assertThat(again.active()).isTrue();
    assertThat(again.startDate()).isEqualTo("2026-03-02");
    assertThat(again.audit().version()).isEqualTo(3);
  }

  @Test
  void aSchoolSaturdayOnARecessIsAConflict() {
    events.create(
        ADMIN, new NewCalendarEvent("RECESS", "2026-10-19", "2026-10-30", "Recesso", null));

    assertCode(
        () ->
            events.create(
                ADMIN,
                new NewCalendarEvent(
                    "SCHOOL_SATURDAY", "2026-10-24", "2026-10-24", "Reposição", "MONDAY")),
        ProblemCode.ACADEMIC_TERM_CONFLICT);
  }

  @Test
  void m12AnEventChangeRevalidatesTheSubstitutionsOnItsDatesBeforeAndAfter() {
    ManageCalendarEvents revalidating =
        new ManageCalendarEvents(store, new FixedSubstitutionReferences(1, false), clock);
    EventChange created =
        revalidating.create(
            ADMIN,
            new NewCalendarEvent(
                "SCHOOL_SATURDAY", "2026-10-24", "2026-10-24", "Reposição", "MONDAY"));
    EventChange moved =
        revalidating.update(
            ADMIN,
            created.event().id(),
            1,
            new CalendarEventPatch(
                Patch.of("2026-10-31"),
                Patch.of("2026-10-31"),
                Patch.absent(),
                Patch.absent(),
                Patch.absent()));

    assertThat(created.reviewFlaggedCount()).isEqualTo(1);
    assertThat(moved.reviewFlaggedCount()).isEqualTo(1);
    LocalDate first = LocalDate.parse("2026-10-24");
    assertThat(store.tasks())
        .extracting(task -> task.selectors())
        .containsExactly(
            List.of(Selector.between(first, first)),
            List.of(Selector.between(first, LocalDate.parse("2026-10-31"))));
    assertThat(store.calendarEvent(created.event().id()).orElseThrow().startDate())
        .isEqualTo("2026-10-31");
    assertCode(
        () ->
            events.update(
                ADMIN,
                created.event().id(),
                1,
                new CalendarEventPatch(
                    Patch.absent(), Patch.absent(), Patch.of("x"), Patch.absent(), Patch.absent())),
        ProblemCode.VERSION_MISMATCH);
  }

  @Test
  void movingAHolidayOntoASchoolSaturdayIsAConflict() {
    events.create(
        ADMIN,
        new NewCalendarEvent("SCHOOL_SATURDAY", "2026-10-24", "2026-10-24", "Reposição", "MONDAY"));
    EventChange holiday =
        events.create(
            ADMIN, new NewCalendarEvent("HOLIDAY", "2026-11-02", "2026-11-02", "Finados", null));

    assertCode(
        () ->
            events.update(
                ADMIN,
                holiday.event().id(),
                1,
                new CalendarEventPatch(
                    Patch.of("2026-10-24"),
                    Patch.of("2026-10-24"),
                    Patch.absent(),
                    Patch.absent(),
                    Patch.absent())),
        ProblemCode.ACADEMIC_TERM_CONFLICT);
  }

  private static NewTimeSlot slot(String name, String start, String end) {
    return new NewTimeSlot(name, "MORNING", start, end, 1);
  }

  private static TimeSlotPatch timesPatch(String start, String end) {
    return new TimeSlotPatch(
        Patch.absent(),
        Patch.absent(),
        Patch.of(start),
        Patch.of(end),
        Patch.absent(),
        Patch.absent());
  }

  private static TimeSlotPatch activePatch(boolean active) {
    return new TimeSlotPatch(
        Patch.absent(),
        Patch.absent(),
        Patch.absent(),
        Patch.absent(),
        Patch.absent(),
        Patch.of(active));
  }

  private static void assertCode(ThrowingCallable call, ProblemCode code) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(DomainException.class, ex -> assertThat(ex.code()).isEqualTo(code));
  }
}
