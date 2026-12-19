package com.arturferreto.subdoc.substitution.application;

import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CHEMISTRY_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CLOCK;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.JOAO;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M1;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MARIA;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MARIA_ON_FRIDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MATH_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.NOW;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.inStatus;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.pending;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.swap;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import com.arturferreto.subdoc.academic.application.InMemoryAcademicStore;
import com.arturferreto.subdoc.academic.domain.AcademicTerm;
import com.arturferreto.subdoc.academic.domain.AcademicTermId;
import com.arturferreto.subdoc.academic.domain.RecordAudit;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.shared.domain.Patch;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import com.arturferreto.subdoc.substitution.application.ReadDashboard.Bar;
import com.arturferreto.subdoc.substitution.application.ReadDashboard.Bucket;
import com.arturferreto.subdoc.substitution.application.ReadDashboard.Dashboard;
import com.arturferreto.subdoc.substitution.application.ReadDashboard.DashboardQuery;
import com.arturferreto.subdoc.substitution.application.ReadDashboard.Next;
import com.arturferreto.subdoc.substitution.application.ReadDashboard.Pending;
import com.arturferreto.subdoc.substitution.domain.ReviewReasonCode;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import org.junit.jupiter.api.Test;

class ReadDashboardTest {

  private final InMemoryAcademicStore academic = new InMemoryAcademicStore();
  private final InMemorySubstitutionStore store = new InMemorySubstitutionStore();
  private final ReadDashboard dashboard =
      new ReadDashboard(store, academic, new SearchSubstitutions(store, CLOCK), CLOCK);

  private int next = 1;

  private Substitution saved(Substitution s) {
    store.inTransaction(
        tx -> {
          tx.save(s);
          return null;
        });
    return s;
  }

  private Substitution joaoOn(String date) {
    return saved(pending("s" + next++, JOAO, CHEMISTRY_2, LocalDate.parse(date), M1));
  }

  private Substitution joaoOn(String date, SubstitutionStatus status) {
    return saved(
        inStatus(
            pending("s" + next++, JOAO, CHEMISTRY_2, LocalDate.parse(date), M1), status, MARIA));
  }

  private static DashboardQuery period(String period, String from, String to) {
    return new DashboardQuery(period, from, to, null, null, null, null, null);
  }

  private static DashboardQuery teacher(String period, String teacherId) {
    return new DashboardQuery(period, null, null, teacherId, null, null, null, null);
  }

  private void deactivate(int year, int semester) {
    AcademicTerm term =
        academic.findAcademicTerms().stream()
            .filter(t -> t.id().equals(AcademicTermId.of(year, semester)))
            .findFirst()
            .orElseThrow();
    academic.add(
        term.edit(Patch.absent(), Patch.absent(), Patch.of(false), new UserId("dora"), NOW));
  }

  private void term(int year, int semester, String start, String end) {
    academic.add(
        new AcademicTerm(
            AcademicTermId.of(year, semester),
            year,
            semester,
            LocalDate.parse(start),
            LocalDate.parse(end),
            RecordAudit.created(new UserId("dora"), NOW)));
  }

  @Test
  void aMonthComparesWithThePreviousOneWithoutTheCancelledAndASwapCountsOnce() {
    joaoOn("2026-10-14");
    saved(
        inStatus(
            swap("w1", CHEMISTRY_2, LocalDate.parse("2026-10-14"), MARIA_ON_FRIDAY, M1),
            SubstitutionStatus.CONFIRMED,
            MARIA));
    joaoOn("2026-10-08", SubstitutionStatus.CANCELLED);
    joaoOn("2026-09-10");
    joaoOn("2025-03-02");

    Dashboard month = dashboard.dashboard(period("MONTH", null, null));

    assertThat(month.periodStart()).isEqualTo(LocalDate.parse("2026-10-01"));
    assertThat(month.periodEnd()).isEqualTo(LocalDate.parse("2026-10-31"));
    assertThat(month.previousStart()).isEqualTo(LocalDate.parse("2026-09-01"));
    assertThat(month.previousEnd()).isEqualTo(LocalDate.parse("2026-09-30"));
    assertThat(month.inProgress()).isTrue();
    assertThat(month.currentCount()).isEqualTo(2);
    assertThat(month.previousCount()).isEqualTo(1);
    assertThat(List.of(month.classSwapCount(), month.previousClassSwapCount()))
        .containsExactly(1L, 0L);
    assertThat(month.deltaPercent()).isEqualTo(100.0);
    assertThat(month.totalCount()).isEqualTo(4);
    assertThat(month.termId()).isNull();
  }

  @Test
  void theWeekTheYearAndACustomRangeHaveTheirPreviousPeriods() {
    Dashboard week = dashboard.dashboard(period("WEEK", "2026-10-14", null));
    assertThat(
            List.of(week.periodStart(), week.periodEnd(), week.previousStart(), week.previousEnd()))
        .containsExactly(
            LocalDate.parse("2026-10-12"),
            LocalDate.parse("2026-10-18"),
            LocalDate.parse("2026-10-05"),
            LocalDate.parse("2026-10-11"));
    assertThat(week.bucket()).isEqualTo(Bucket.DAY);
    assertThat(week.series()).hasSize(7);

    Dashboard year = dashboard.dashboard(period("YEAR", "2025-06-01", null));
    assertThat(
            List.of(year.periodStart(), year.periodEnd(), year.previousStart(), year.previousEnd()))
        .containsExactly(
            LocalDate.parse("2025-01-01"),
            LocalDate.parse("2025-12-31"),
            LocalDate.parse("2024-01-01"),
            LocalDate.parse("2024-12-31"));
    assertThat(year.inProgress()).isFalse();
    assertThat(year.bucket()).isEqualTo(Bucket.MONTH);
    assertThat(year.series()).hasSize(12);

    Dashboard custom = dashboard.dashboard(period("CUSTOM", "2026-10-01", "2026-10-10"));
    assertThat(List.of(custom.previousStart(), custom.previousEnd()))
        .containsExactly(LocalDate.parse("2026-09-21"), LocalDate.parse("2026-09-30"));
    assertThat(custom.bucket()).isEqualTo(Bucket.DAY);
    assertThat(dashboard.dashboard(period("CUSTOM", "2026-01-01", "2026-05-31")).bucket())
        .isEqualTo(Bucket.WEEK);
    assertThat(dashboard.dashboard(period("CUSTOM", "2026-01-01", "2026-12-31")).bucket())
        .isEqualTo(Bucket.MONTH);
  }

  @Test
  void theSemesterIsTheRegisteredTermAndWithoutOneIsAnError() {
    assertThatThrownBy(() -> dashboard.dashboard(period("SEMESTER", null, null)))
        .isInstanceOfSatisfying(
            DomainException.class,
            e -> assertThat(e.code()).isEqualTo(ProblemCode.ACADEMIC_TERM_NOT_CONFIGURED));

    term(2026, 1, "2026-02-23", "2026-07-10");
    term(2026, 2, "2026-07-27", "2026-12-18");
    joaoOn("2026-10-14");
    joaoOn("2026-03-02");

    Dashboard semester = dashboard.dashboard(period("SEMESTER", null, null));

    assertThat(semester.termId()).isEqualTo("2026_2");
    assertThat(List.of(semester.periodStart(), semester.periodEnd()))
        .containsExactly(LocalDate.parse("2026-07-27"), LocalDate.parse("2026-12-18"));
    assertThat(List.of(semester.previousStart(), semester.previousEnd()))
        .containsExactly(LocalDate.parse("2026-02-23"), LocalDate.parse("2026-07-10"));
    assertThat(semester.currentCount()).isEqualTo(1);
    assertThat(semester.previousCount()).isEqualTo(1);
    assertThat(semester.bucket()).isEqualTo(Bucket.MONTH);
    assertThat(semester.series())
        .extracting(Bar::start)
        .first()
        .isEqualTo(LocalDate.parse("2026-07-27"));
  }

  @Test
  void aDeactivatedTermIsNoSemester() {
    term(2026, 1, "2026-02-23", "2026-07-10");
    term(2026, 2, "2026-07-27", "2026-12-18");
    deactivate(2026, 2);

    assertThat(dashboard.dashboard(period("SEMESTER", null, null)).termId()).isEqualTo("2026_1");

    deactivate(2026, 1);
    assertThatThrownBy(() -> dashboard.dashboard(period("SEMESTER", null, null)))
        .isInstanceOfSatisfying(
            DomainException.class,
            e -> assertThat(e.code()).isEqualTo(ProblemCode.ACADEMIC_TERM_NOT_CONFIGURED));
  }

  @Test
  void beforeTheFirstTermTheSemesterIsTheFirstTerm() {
    term(2026, 1, "2026-02-23", "2026-07-10");
    term(2026, 2, "2026-07-27", "2026-12-18");
    joaoOn("2026-03-02");

    Dashboard semester = dashboard.dashboard(period("SEMESTER", "2026-01-15", null));

    assertThat(semester.termId()).isEqualTo("2026_1");
    assertThat(
            List.of(
                semester.periodStart(),
                semester.periodEnd(),
                semester.previousStart(),
                semester.previousEnd()))
        .containsExactly(
            LocalDate.parse("2026-02-23"),
            LocalDate.parse("2026-07-10"),
            LocalDate.parse("2025-10-08"),
            LocalDate.parse("2026-02-22"));
    assertThat(semester.inProgress()).isFalse();
    assertThat(semester.currentCount()).isEqualTo(1);
  }

  @Test
  void aTeacherRequestedWhatIsNotCancelledAndPerformedOnlyWhatIsCompleted() {
    joaoOn("2026-10-05");
    joaoOn("2026-10-06", SubstitutionStatus.COMPLETED);
    joaoOn("2026-10-07", SubstitutionStatus.CANCELLED);
    saved(
        inStatus(
            pending("m1", MARIA, MATH_2, LocalDate.parse("2026-10-08"), M1),
            SubstitutionStatus.COMPLETED,
            JOAO));
    saved(
        inStatus(
            pending("m2", MARIA, MATH_2, LocalDate.parse("2026-10-09"), M1),
            SubstitutionStatus.CONFIRMED,
            JOAO));
    store.name(JOAO.id(), JOAO.name());

    Dashboard joao = dashboard.dashboard(teacher("MONTH", "joao"));

    assertThat(joao.teacher().name()).isEqualTo("João Silva");
    assertThat(joao.teacher().requested()).isEqualTo(2);
    assertThat(joao.teacher().performed()).isEqualTo(1);
    assertThat(dashboard.dashboard(period("MONTH", null, null)).teacher()).isNull();
    assertInvalid(teacher("MONTH", "nobody"), tuple("teacher_id", FieldErrorCode.INVALID_VALUE));
  }

  @Test
  void theRequestersOfThePeriodComeMostFirstAndTheOverdueIgnoreThePeriod() {
    joaoOn("2026-10-05");
    joaoOn("2026-10-06");
    saved(pending("m1", MARIA, MATH_2, LocalDate.parse("2026-10-07"), M1));
    joaoOn("2026-08-20", SubstitutionStatus.WAITING_CONFIRMATION);

    Dashboard month = dashboard.dashboard(period("MONTH", null, null));

    assertThat(month.requesters())
        .extracting(r -> r.id().value(), ReadDashboard.Requester::count)
        .containsExactly(tuple("joao", 2L), tuple("maria", 1L));
    assertThat(month.overdueCount()).isEqualTo(4);
    assertThat(month.previousCount()).isZero();
    assertThat(month.deltaPercent()).isNull();
  }

  @Test
  void aMonthIsDrawnByWeekFromItsFirstDayAndThenEachMonday() {
    joaoOn("2026-10-02");
    joaoOn("2026-10-05");
    joaoOn("2026-10-06");
    joaoOn("2026-10-31");

    Dashboard month = dashboard.dashboard(period("MONTH", null, null));

    assertThat(month.bucket()).isEqualTo(Bucket.WEEK);
    assertThat(month.series())
        .extracting(bar -> bar.start().toString(), Bar::count)
        .containsExactly(
            tuple("2026-10-01", 1L),
            tuple("2026-10-05", 2L),
            tuple("2026-10-12", 0L),
            tuple("2026-10-19", 0L),
            tuple("2026-10-26", 1L));
  }

  @Test
  void theHubCountsItsThreePendingLines() {
    assertThat(dashboard.pending().nextWithoutSubstitute()).isNull();
    joaoOn("2026-10-25");
    joaoOn("2026-10-20");
    joaoOn("2026-10-02");
    joaoOn("2026-10-01", SubstitutionStatus.WAITING_CONFIRMATION);
    saved(
        inStatus(
                pending("r1", JOAO, CHEMISTRY_2, LocalDate.parse("2026-10-21"), M1),
                SubstitutionStatus.CONFIRMED,
                MARIA)
            .flagged(ReviewReasonCode.SUBSTITUTE_SCHEDULE_CONFLICT, NOW));
    joaoOn("2026-10-22", SubstitutionStatus.CANCELLED);

    assertThat(dashboard.pending())
        .isEqualTo(
            new Pending(
                2, 2, 1, new Next(LocalDate.parse("2026-10-20"), LocalTime.parse("08:20"))));
  }

  @Test
  void aMalformedQueryAnswersOnItsFields() {
    assertInvalid(period(null, null, null), tuple("period", FieldErrorCode.REQUIRED));
    assertInvalid(period("DAY", null, null), tuple("period", FieldErrorCode.INVALID_VALUE));
    assertInvalid(
        period("CUSTOM", null, null),
        tuple("date_from", FieldErrorCode.REQUIRED),
        tuple("date_to", FieldErrorCode.REQUIRED));
    assertInvalid(
        period("CUSTOM", "2026-10-10", "2026-10-01"),
        tuple("date_to", FieldErrorCode.START_NOT_BEFORE_END));
  }

  private void assertInvalid(DashboardQuery query, org.assertj.core.groups.Tuple... errors) {
    assertThatThrownBy(() -> dashboard.dashboard(query))
        .isInstanceOfSatisfying(
            DomainException.class,
            e ->
                assertThat(e.violations())
                    .extracting(FieldViolation::field, FieldViolation::code)
                    .containsExactlyInAnyOrder(errors));
  }
}
