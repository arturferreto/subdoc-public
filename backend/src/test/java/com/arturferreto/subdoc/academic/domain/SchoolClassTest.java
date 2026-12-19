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
import org.junit.jupiter.api.Test;

class SchoolClassTest {

  private final Course course = Course.create(new CourseId("c1"), "Informática", "INF", ADMIN, NOW);

  @Test
  void aNewClassCopiesTheCourseName() {
    SchoolClass created =
        SchoolClass.create(new ClassId("k1"), course, " 1º Ano ", 2026, null, ADMIN, NOW);

    assertThat(created.courseId()).isEqualTo(course.id());
    assertThat(created.courseName()).isEqualTo("Informática");
    assertThat(created.name()).isEqualTo("1º Ano");
    assertThat(created.year()).isEqualTo(2026);
    assertThat(created.semester()).isNull();
    assertThat(created.audit().version()).isEqualTo(1);
  }

  @Test
  void theFieldsAreChecked() {
    assertThatThrownBy(() -> SchoolClass.create(new ClassId("k1"), course, "", 1999, 3, ADMIN, NOW))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex ->
                assertThat(ex.violations())
                    .extracting(FieldViolation::field, FieldViolation::code)
                    .containsExactly(
                        tuple("name", FieldErrorCode.REQUIRED),
                        tuple("year", FieldErrorCode.INVALID_VALUE),
                        tuple("semester", FieldErrorCode.INVALID_VALUE)));
    assertThatThrownBy(
            () -> SchoolClass.create(new ClassId("k1"), course, "1º Ano", null, 1, ADMIN, NOW))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> assertThat(ex.violations().getFirst().code()).isEqualTo(FieldErrorCode.REQUIRED));
    assertThat(SchoolClass.create(new ClassId("k1"), course, "x", 2000, 2, ADMIN, NOW).semester())
        .isEqualTo(2);
    assertThat(SchoolClass.create(new ClassId("k1"), course, "x", 2100, 1, ADMIN, NOW).year())
        .isEqualTo(2100);
  }

  @Test
  void anInactiveCourseTakesNoNewClass() {
    Course inactive = course.edit(Patch.absent(), Patch.absent(), Patch.of(false), ADMIN, NOW);

    assertThatThrownBy(
            () -> SchoolClass.create(new ClassId("k1"), inactive, "1º Ano", 2026, null, ADMIN, NOW))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> assertThat(ex.code()).isEqualTo(ProblemCode.INACTIVE_REFERENCE));
  }

  @Test
  void aSemesterSentAsNullMakesTheClassYearly() {
    SchoolClass half =
        SchoolClass.create(new ClassId("k1"), course, "Turma A", 2026, 2, ADMIN, NOW);

    SchoolClass yearly =
        half.edit(Patch.absent(), Patch.absent(), Patch.of(null), Patch.absent(), ADMIN, NOW);

    assertThat(yearly.semester()).isNull();
    assertThat(yearly.audit().version()).isEqualTo(2);
    assertThat(
            half.edit(Patch.absent(), Patch.absent(), Patch.absent(), Patch.absent(), ADMIN, NOW))
        .isSameAs(half);
    assertThat(half.edit(Patch.absent(), Patch.of(2026), Patch.of(2), Patch.of(true), ADMIN, NOW))
        .isSameAs(half);
  }

  @Test
  void anEditChecksTheSentFields() {
    SchoolClass created =
        SchoolClass.create(new ClassId("k1"), course, "Turma A", 2026, 2, ADMIN, NOW);

    assertThatThrownBy(
            () ->
                created.edit(
                    Patch.of(" "), Patch.of(null), Patch.of(0), Patch.absent(), ADMIN, NOW))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex ->
                assertThat(ex.violations())
                    .extracting(FieldViolation::field)
                    .containsExactly("name", "year", "semester"));
  }

  @Test
  void courseNameAndYearMakeTheUniqueKey() {
    SchoolClass a = SchoolClass.create(new ClassId("k1"), course, "Turma A", 2026, 1, ADMIN, NOW);
    SchoolClass sameKey =
        SchoolClass.create(new ClassId("k2"), course, " turma  a", 2026, 2, ADMIN, NOW);
    SchoolClass otherYear =
        SchoolClass.create(new ClassId("k3"), course, "Turma A", 2027, 1, ADMIN, NOW);

    assertThat(sameKey.uniqueKey()).isEqualTo(a.uniqueKey());
    assertThat(otherYear.uniqueKey()).isNotEqualTo(a.uniqueKey());
  }
}
