package com.arturferreto.subdoc.substitution.application;

import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.academic.domain.AcademicTerm;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import com.arturferreto.subdoc.substitution.application.SearchSubstitutions.SearchQuery;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import com.arturferreto.subdoc.substitution.domain.SubstitutionSummary;
import com.arturferreto.subdoc.substitution.domain.SubstitutionType;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class ReadDashboard {

  public record DashboardQuery(
      String period,
      String dateFrom,
      String dateTo,
      String teacherId,
      String courseId,
      String classId,
      String subjectId,
      String substitutionType) {}

  public enum Bucket {
    DAY,
    WEEK,
    MONTH
  }

  public record Bar(LocalDate start, long count) {}

  public record Requester(UserId id, String name, long count) {}

  public record TeacherCard(UserId id, String name, long requested, long performed) {}

  public record Dashboard(
      LocalDate periodStart,
      LocalDate periodEnd,
      LocalDate previousStart,
      LocalDate previousEnd,
      boolean inProgress,
      String termId,
      long totalCount,
      long currentCount,
      long previousCount,
      long classSwapCount,
      long previousClassSwapCount,
      Double deltaPercent,
      long overdueCount,
      List<Requester> requesters,
      TeacherCard teacher,
      Bucket bucket,
      List<Bar> series) {}

  public record Pending(
      long withoutSubstitute, long overdue, long reviewRequired, Next nextWithoutSubstitute) {}

  public record Next(LocalDate date, LocalTime startTime) {}

  private enum Period {
    WEEK,
    MONTH,
    SEMESTER,
    YEAR,
    CUSTOM
  }

  private record Range(LocalDate start, LocalDate end) {

    boolean contains(LocalDate date) {
      return !date.isBefore(start) && !date.isAfter(end);
    }

    long days() {
      return ChronoUnit.DAYS.between(start, end) + 1;
    }

    Range before() {
      return new Range(start.minusDays(days()), start.minusDays(1));
    }
  }

  private static final Set<SubstitutionStatus> OVERDUE =
      EnumSet.of(SubstitutionStatus.PENDING_SUBSTITUTE, SubstitutionStatus.WAITING_CONFIRMATION);

  private final SubstitutionStore store;
  private final AcademicStore academic;
  private final SearchSubstitutions search;
  private final Clock clock;

  public ReadDashboard(
      SubstitutionStore store, AcademicStore academic, SearchSubstitutions search, Clock clock) {
    this.store = store;
    this.academic = academic;
    this.search = search;
    this.clock = clock;
  }

  public Dashboard dashboard(DashboardQuery query) {
    List<FieldViolation> violations = new ArrayList<>();
    Period period = period(query.period(), violations);
    LocalDate from = date("date_from", query.dateFrom(), violations);
    LocalDate to = date("date_to", query.dateTo(), violations);
    if (period == Period.CUSTOM) {
      if (from == null && query.dateFrom() == null) {
        violations.add(required("date_from"));
      }
      if (to == null && query.dateTo() == null) {
        violations.add(required("date_to"));
      }
      if (from != null && to != null && to.isBefore(from)) {
        violations.add(
            new FieldViolation(
                "date_to", FieldErrorCode.START_NOT_BEFORE_END, "date_to comes before date_from"));
      }
    }
    List<SubstitutionSummary> items = List.of();
    try {
      items =
          search.all(
              new SearchQuery(
                  null,
                  null,
                  query.teacherId(),
                  query.courseId(),
                  query.classId(),
                  query.subjectId(),
                  List.of(),
                  query.substitutionType(),
                  null,
                  null,
                  null,
                  null,
                  null,
                  null));
    } catch (DomainException e) {
      violations.addAll(e.violations());
    }
    if (!violations.isEmpty()) {
      throw DomainException.invalid(violations);
    }
    UserId teacher = query.teacherId() == null ? null : new UserId(query.teacherId());
    String teacherName = teacher == null ? null : store.teacherNames(List.of(teacher)).get(teacher);
    if (teacher != null && teacherName == null) {
      throw DomainException.invalid(
          "teacher_id", FieldErrorCode.INVALID_VALUE, "The teacher does not exist");
    }
    LocalDate today = LocalDate.now(clock);
    LocalDate reference = from == null ? today : from;
    String termId = null;
    Range current;
    Range previous;
    switch (period) {
      case WEEK -> {
        LocalDate monday = reference.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        current = new Range(monday, monday.plusDays(6));
        previous = current.before();
      }
      case MONTH -> {
        LocalDate first = reference.withDayOfMonth(1);
        current = new Range(first, first.plusMonths(1).minusDays(1));
        previous = new Range(first.minusMonths(1), first.minusDays(1));
      }
      case YEAR -> {
        LocalDate first = reference.withDayOfYear(1);
        current = new Range(first, first.plusYears(1).minusDays(1));
        previous = new Range(first.minusYears(1), first.minusDays(1));
      }
      case SEMESTER -> {
        List<AcademicTerm> terms =
            academic.findAcademicTerms().stream()
                .filter(AcademicTerm::active)
                .sorted(Comparator.comparing(AcademicTerm::startDate))
                .toList();
        if (terms.isEmpty()) {
          throw new DomainException(
              ProblemCode.ACADEMIC_TERM_NOT_CONFIGURED, "No active academic term is registered");
        }
        int index = 0;
        for (int i = 1; i < terms.size(); i++) {
          if (!terms.get(i).startDate().isAfter(reference)) {
            index = i;
          }
        }
        AcademicTerm term = terms.get(index);
        termId = term.id().value();
        current = new Range(term.startDate(), term.endDate());
        previous =
            index > 0
                ? new Range(terms.get(index - 1).startDate(), terms.get(index - 1).endDate())
                : current.before();
      }
      default -> {
        current = new Range(from, to);
        previous = current.before();
      }
    }
    List<SubstitutionSummary> counted =
        items.stream().filter(item -> item.status() != SubstitutionStatus.CANCELLED).toList();
    List<SubstitutionSummary> inPeriod =
        counted.stream().filter(item -> current.contains(item.date())).toList();
    List<SubstitutionSummary> inPrevious =
        counted.stream().filter(item -> previous.contains(item.date())).toList();
    long previousCount = inPrevious.size();
    Bucket bucket = bucket(period, current);
    return new Dashboard(
        current.start(),
        current.end(),
        previous.start(),
        previous.end(),
        current.contains(today),
        termId,
        counted.size(),
        inPeriod.size(),
        previousCount,
        swaps(inPeriod),
        swaps(inPrevious),
        previousCount == 0
            ? null
            : Math.round((inPeriod.size() - previousCount) * 1000.0 / previousCount) / 10.0,
        items.stream()
            .filter(item -> OVERDUE.contains(item.status()) && item.date().isBefore(today))
            .count(),
        requesters(inPeriod),
        teacher == null ? null : card(teacher, teacherName, inPeriod),
        bucket,
        series(bucket, current, inPeriod));
  }

  public Pending pending() {
    LocalDate today = LocalDate.now(clock);
    List<SubstitutionSummary> open =
        store.findWithStatus(
            EnumSet.of(
                SubstitutionStatus.PENDING_SUBSTITUTE,
                SubstitutionStatus.WAITING_CONFIRMATION,
                SubstitutionStatus.CONFIRMED));
    List<SubstitutionSummary> withoutSubstitute =
        open.stream()
            .filter(item -> item.status() == SubstitutionStatus.PENDING_SUBSTITUTE)
            .filter(item -> !item.date().isBefore(today))
            .toList();
    return new Pending(
        withoutSubstitute.size(),
        open.stream()
            .filter(item -> OVERDUE.contains(item.status()) && item.date().isBefore(today))
            .count(),
        open.stream().filter(item -> item.reviewRequired() && !item.date().isBefore(today)).count(),
        withoutSubstitute.stream()
            .min(
                Comparator.comparing(SubstitutionSummary::date)
                    .thenComparing(item -> item.range().start()))
            .map(item -> new Next(item.date(), item.range().start()))
            .orElse(null));
  }

  private static long swaps(List<SubstitutionSummary> items) {
    return items.stream().filter(item -> item.type() == SubstitutionType.CLASS_SWAP).count();
  }

  private static List<Requester> requesters(List<SubstitutionSummary> inPeriod) {
    Map<UserId, Requester> byId = new LinkedHashMap<>();
    for (SubstitutionSummary item : inPeriod) {
      Requester seen = byId.get(item.requester().id());
      byId.put(
          item.requester().id(),
          new Requester(
              item.requester().id(),
              seen == null ? item.requester().name() : seen.name(),
              seen == null ? 1 : seen.count() + 1));
    }
    return byId.values().stream()
        .sorted(Comparator.comparing(Requester::count).reversed().thenComparing(Requester::name))
        .toList();
  }

  private static TeacherCard card(UserId teacher, String name, List<SubstitutionSummary> inPeriod) {
    long requested =
        inPeriod.stream().filter(item -> item.requester().id().equals(teacher)).count();
    long performed =
        inPeriod.stream()
            .filter(item -> item.status() == SubstitutionStatus.COMPLETED)
            .filter(item -> item.substitute() != null && item.substitute().id().equals(teacher))
            .count();
    return new TeacherCard(teacher, name, requested, performed);
  }

  private static Bucket bucket(Period period, Range range) {
    return switch (period) {
      case WEEK -> Bucket.DAY;
      case MONTH -> Bucket.WEEK;
      case SEMESTER, YEAR -> Bucket.MONTH;
      case CUSTOM ->
          range.days() <= 31 ? Bucket.DAY : range.days() <= 26 * 7 ? Bucket.WEEK : Bucket.MONTH;
    };
  }

  private static List<Bar> series(Bucket bucket, Range range, List<SubstitutionSummary> inPeriod) {
    List<LocalDate> starts = new ArrayList<>();
    LocalDate start = range.start();
    while (!start.isAfter(range.end())) {
      starts.add(start);
      start =
          switch (bucket) {
            case DAY -> start.plusDays(1);
            case WEEK -> start.with(TemporalAdjusters.next(DayOfWeek.MONDAY));
            case MONTH -> start.with(TemporalAdjusters.firstDayOfNextMonth());
          };
    }
    List<Bar> bars = new ArrayList<>();
    for (int i = 0; i < starts.size(); i++) {
      LocalDate first = starts.get(i);
      LocalDate next = i + 1 < starts.size() ? starts.get(i + 1) : range.end().plusDays(1);
      bars.add(
          new Bar(
              first,
              inPeriod.stream()
                  .filter(item -> !item.date().isBefore(first) && item.date().isBefore(next))
                  .count()));
    }
    return bars;
  }

  private static Period period(String value, List<FieldViolation> violations) {
    if (value == null) {
      violations.add(required("period"));
      return null;
    }
    for (Period period : Period.values()) {
      if (period.name().equals(value)) {
        return period;
      }
    }
    violations.add(
        new FieldViolation(
            "period", FieldErrorCode.INVALID_VALUE, "WEEK, MONTH, SEMESTER, YEAR or CUSTOM"));
    return null;
  }

  private static LocalDate date(String field, String value, List<FieldViolation> violations) {
    if (value == null) {
      return null;
    }
    try {
      return LocalDate.parse(value);
    } catch (DateTimeParseException e) {
      violations.add(
          new FieldViolation(field, FieldErrorCode.INVALID_FORMAT, field + " must be YYYY-MM-DD"));
      return null;
    }
  }

  private static FieldViolation required(String field) {
    return new FieldViolation(field, FieldErrorCode.REQUIRED, field + " is required");
  }
}
