package com.arturferreto.subdoc.academic.domain;

import static com.arturferreto.subdoc.academic.domain.CourseTest.ADMIN;
import static com.arturferreto.subdoc.academic.domain.CourseTest.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.shared.domain.Patch;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class AcademicTermTest {

  private final AcademicTerm first = term(2026, 1, "2026-02-23", "2026-07-10");

  @Test
  void theIdIsTheYearAndTheSemester() {
    assertThat(first.id()).isEqualTo(new AcademicTermId("2026_1"));
    assertThat(first.neighbourIds())
        .extracting(AcademicTermId::value)
        .containsExactly("2025_1", "2025_2", "2026_1", "2026_2", "2027_1", "2027_2");
  }

  @Test
  void aThirdSemesterIsRefused() {
    assertThatThrownBy(() -> AcademicTerm.create(2026, 3, "2026-08-01", "2026-12-01", ADMIN, NOW))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex ->
                assertThat(ex.violations())
                    .extracting(FieldViolation::field, FieldViolation::code)
                    .containsExactly(tuple("semester", FieldErrorCode.INVALID_VALUE)));
  }

  @Test
  void theDatesMustFitTheYear() {
    assertField(
        () -> AcademicTerm.create(2026, 1, "2026-07-10", "2026-02-23", ADMIN, NOW),
        "end_date",
        FieldErrorCode.TERM_DATES_INVALID);
    assertField(
        () -> AcademicTerm.create(2026, 1, "2025-12-01", "2026-02-23", ADMIN, NOW),
        "start_date",
        FieldErrorCode.TERM_DATES_INVALID);
    assertField(
        () -> AcademicTerm.create(2026, 2, "2026-08-01", "2028-01-10", ADMIN, NOW),
        "end_date",
        FieldErrorCode.TERM_DATES_INVALID);
    assertField(
        () -> AcademicTerm.create(2026, 2, "2026-08-01", "01/12/2026", ADMIN, NOW),
        "end_date",
        FieldErrorCode.INVALID_FORMAT);
    assertThat(term(2026, 2, "2026-08-01", "2027-02-10").endDate().getYear()).isEqualTo(2027);
    assertThat(term(2026, 1, "2026-03-02", "2026-03-02").startDate()).isEqualTo("2026-03-02");
  }

  @Test
  void overlappingTermsConflict() {
    AcademicTerm second = term(2026, 2, "2026-07-10", "2026-12-18");

    assertCode(
        () -> second.requireCompatibleWith(List.of(first)), ProblemCode.ACADEMIC_TERM_CONFLICT);
    AcademicTerm nextYear = term(2027, 1, "2027-02-01", "2027-07-01");
    AcademicTerm longSecond = term(2026, 2, "2026-08-01", "2027-02-15");
    assertCode(
        () -> nextYear.requireCompatibleWith(List.of(longSecond)),
        ProblemCode.ACADEMIC_TERM_CONFLICT);
  }

  @Test
  void theFirstTermEndsBeforeTheSecondBegins() {
    AcademicTerm secondBeforeFirst = term(2026, 2, "2026-01-05", "2026-02-10");

    assertCode(
        () -> secondBeforeFirst.requireCompatibleWith(List.of(first)),
        ProblemCode.ACADEMIC_TERM_CONFLICT);
    term(2026, 2, "2026-07-27", "2026-12-18").requireCompatibleWith(List.of(first));
  }

  @Test
  void inactiveTermsDoNotCount() {
    AcademicTerm inactive = first.edit(Patch.absent(), Patch.absent(), Patch.of(false), ADMIN, NOW);
    AcademicTerm overlapping = term(2026, 2, "2026-07-01", "2026-12-18");

    overlapping.requireCompatibleWith(List.of(inactive));
    inactive.requireCompatibleWith(List.of(overlapping));
  }

  @Test
  void anEditChangesTheDatesAndRegisteringAnInactiveTermAgainReactivatesIt() {
    AcademicTerm edited =
        first.edit(Patch.absent(), Patch.of("2026-07-17"), Patch.absent(), ADMIN, NOW);
    assertThat(edited.endDate()).isEqualTo("2026-07-17");
    assertThat(edited.audit().version()).isEqualTo(2);
    assertThat(first.edit(Patch.of("2026-02-23"), Patch.absent(), Patch.absent(), ADMIN, NOW))
        .isSameAs(first);

    assertCode(() -> first.reactivate(first, ADMIN, NOW), ProblemCode.DUPLICATE_RESOURCE);
    AcademicTerm inactive = first.edit(Patch.absent(), Patch.absent(), Patch.of(false), ADMIN, NOW);
    AcademicTerm again = inactive.reactivate(term(2026, 1, "2026-03-02", "2026-07-03"), ADMIN, NOW);
    assertThat(again.active()).isTrue();
    assertThat(again.startDate()).isEqualTo("2026-03-02");
    assertThat(again.audit().version()).isEqualTo(3);
  }

  private static AcademicTerm term(int year, int semester, String start, String end) {
    return AcademicTerm.create(year, semester, start, end, ADMIN, NOW);
  }

  private static void assertCode(ThrowingCallable call, ProblemCode code) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(DomainException.class, ex -> assertThat(ex.code()).isEqualTo(code));
  }

  private static void assertField(ThrowingCallable call, String field, FieldErrorCode code) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(
            DomainException.class,
            ex ->
                assertThat(ex.violations())
                    .extracting(FieldViolation::field, FieldViolation::code)
                    .contains(tuple(field, code)));
  }
}
