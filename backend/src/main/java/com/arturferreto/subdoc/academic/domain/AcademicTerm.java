package com.arturferreto.subdoc.academic.domain;

import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.Patch;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Objects;

public record AcademicTerm(
    AcademicTermId id,
    int year,
    int semester,
    LocalDate startDate,
    LocalDate endDate,
    RecordAudit audit) {

  static final int MIN_YEAR = 2000;
  static final int MAX_YEAR = 2100;

  public AcademicTerm {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(startDate, "startDate");
    Objects.requireNonNull(endDate, "endDate");
    Objects.requireNonNull(audit, "audit");
  }

  public static AcademicTerm create(
      Integer year, Integer semester, String startDate, String endDate, UserId by, Instant now) {
    FieldChecks checks = new FieldChecks();
    Integer checkedYear = checks.between("year", year, MIN_YEAR, MAX_YEAR);
    Integer checkedSemester = checks.between("semester", semester, 1, 2);
    LocalDate start = checks.date("start_date", startDate);
    LocalDate end = checks.date("end_date", endDate);
    if (checkedYear != null) {
      checkDates(checks, checkedYear, start, end);
    }
    checks.validated();
    return new AcademicTerm(
        AcademicTermId.of(checkedYear, checkedSemester),
        checkedYear,
        checkedSemester,
        start,
        end,
        RecordAudit.created(by, now));
  }

  public AcademicTerm edit(
      Patch<String> newStartDate,
      Patch<String> newEndDate,
      Patch<Boolean> newActive,
      UserId by,
      Instant now) {
    FieldChecks checks = new FieldChecks();
    LocalDate start =
        newStartDate.present() ? checks.date("start_date", newStartDate.value()) : startDate;
    LocalDate end = newEndDate.present() ? checks.date("end_date", newEndDate.value()) : endDate;
    checkDates(checks, year, start, end);
    checks.validated();
    boolean editedActive = newActive.orElse(active());
    if (start.equals(startDate) && end.equals(endDate) && editedActive == active()) {
      return this;
    }
    return new AcademicTerm(id, year, semester, start, end, audit.edited(editedActive, by, now));
  }

  public AcademicTerm reactivate(AcademicTerm requested, UserId by, Instant now) {
    if (active()) {
      throw new DomainException(ProblemCode.DUPLICATE_RESOURCE, "The term is already registered");
    }
    return new AcademicTerm(
        id, year, semester, requested.startDate, requested.endDate, audit.edited(true, by, now));
  }

  public List<AcademicTermId> neighbourIds() {
    List<AcademicTermId> ids = new ArrayList<>();
    for (int y = year - 1; y <= year + 1; y++) {
      ids.add(AcademicTermId.of(y, 1));
      ids.add(AcademicTermId.of(y, 2));
    }
    return ids;
  }

  public void requireCompatibleWith(Collection<AcademicTerm> others) {
    if (!active()) {
      return;
    }
    for (AcademicTerm other : others) {
      if (other.id.equals(id) || !other.active()) {
        continue;
      }
      if (!startDate.isAfter(other.endDate) && !other.startDate.isAfter(endDate)) {
        throw new DomainException(
            ProblemCode.ACADEMIC_TERM_CONFLICT, "The term overlaps the term " + other.id);
      }
      if (other.year == year) {
        AcademicTerm first = semester == 1 ? this : other;
        AcademicTerm second = semester == 1 ? other : this;
        if (!first.endDate.isBefore(second.startDate)) {
          throw new DomainException(
              ProblemCode.ACADEMIC_TERM_CONFLICT, "The 1st term must end before the 2nd begins");
        }
      }
    }
  }

  public boolean active() {
    return audit.active();
  }

  private static void checkDates(FieldChecks checks, int year, LocalDate start, LocalDate end) {
    if (start != null && start.getYear() != year) {
      checks.add("start_date", FieldErrorCode.TERM_DATES_INVALID, "The term starts in its year");
    }
    if (start != null && end != null && end.isBefore(start)) {
      checks.add("end_date", FieldErrorCode.TERM_DATES_INVALID, "The end comes before the start");
    } else if (end != null && end.getYear() > year + 1) {
      checks.add(
          "end_date", FieldErrorCode.TERM_DATES_INVALID, "The term ends at most in the next year");
    }
  }
}
