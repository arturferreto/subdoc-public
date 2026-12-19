package com.arturferreto.subdoc.academic.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.shared.domain.Patch;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class CourseTest {

  static final Instant NOW = Instant.parse("2026-10-14T12:00:00Z");
  static final UserId ADMIN = new UserId("adm");
  static final UserId OTHER_ADMIN = new UserId("adm2");

  @Test
  void aNewCourseIsActiveAtVersionOneWithStrippedTexts() {
    Course course = Course.create(new CourseId("c1"), "  Informática ", " INF ", ADMIN, NOW);

    assertThat(course.name()).isEqualTo("Informática");
    assertThat(course.acronym()).isEqualTo("INF");
    assertThat(course.active()).isTrue();
    assertThat(course.audit()).isEqualTo(new RecordAudit(true, NOW, ADMIN, NOW, ADMIN, 1));
  }

  @Test
  void everyFieldErrorIsReportedAtOnce() {
    assertThatThrownBy(() -> Course.create(new CourseId("c1"), "  ", "A".repeat(21), ADMIN, NOW))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> {
              assertThat(ex.code()).isEqualTo(ProblemCode.VALIDATION_ERROR);
              assertThat(ex.violations())
                  .extracting(FieldViolation::field, FieldViolation::code)
                  .containsExactly(
                      org.assertj.core.groups.Tuple.tuple("name", FieldErrorCode.REQUIRED),
                      org.assertj.core.groups.Tuple.tuple("acronym", FieldErrorCode.MAX_LENGTH));
            });
  }

  @Test
  void aNameOfNoBreakSpacesIsBlank() {
    String nbsp = String.valueOf((char) 0x00A0);
    String ideographicSpace = String.valueOf((char) 0x3000);

    assertThatThrownBy(
            () ->
                Course.create(
                    new CourseId("c1"), nbsp + ideographicSpace, nbsp + "INF", ADMIN, NOW))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> assertThat(ex.violations().getFirst().code()).isEqualTo(FieldErrorCode.REQUIRED));
    assertThat(
            Course.create(new CourseId("c1"), "Informática", nbsp + "INF" + nbsp, ADMIN, NOW)
                .acronym())
        .isEqualTo("INF");
  }

  @Test
  void lengthsCountCodePoints() {
    String name = "😀".repeat(120);

    assertThat(Course.create(new CourseId("c1"), name, "A".repeat(20), ADMIN, NOW).name())
        .isEqualTo(name);
    assertThatThrownBy(() -> Course.create(new CourseId("c1"), name + "a", "INF", ADMIN, NOW))
        .isInstanceOf(DomainException.class);
  }

  @Test
  void anEditChangesOnlyTheSentFieldsAndBumpsTheVersionOnce() {
    Course course = Course.create(new CourseId("c1"), "Informática", "INF", ADMIN, NOW);
    Instant later = NOW.plusSeconds(60);

    Course edited =
        course.edit(
            Patch.of("Informática Integrado"), Patch.absent(), Patch.of(false), OTHER_ADMIN, later);

    assertThat(edited.name()).isEqualTo("Informática Integrado");
    assertThat(edited.acronym()).isEqualTo("INF");
    assertThat(edited.active()).isFalse();
    assertThat(edited.audit()).isEqualTo(new RecordAudit(false, NOW, ADMIN, later, OTHER_ADMIN, 2));
  }

  @Test
  void anEditWithoutChangesKeepsTheCourse() {
    Course course = Course.create(new CourseId("c1"), "Informática", "INF", ADMIN, NOW);

    assertThat(course.edit(Patch.of(" Informática "), Patch.of("INF"), Patch.of(true), ADMIN, NOW))
        .isSameAs(course);
    assertThat(course.edit(Patch.absent(), Patch.absent(), Patch.absent(), ADMIN, NOW))
        .isSameAs(course);
  }

  @Test
  void anEditCannotClearTheName() {
    Course course = Course.create(new CourseId("c1"), "Informática", "INF", ADMIN, NOW);

    assertThatThrownBy(
            () -> course.edit(Patch.of(null), Patch.absent(), Patch.absent(), ADMIN, NOW))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> assertThat(ex.violations().getFirst().code()).isEqualTo(FieldErrorCode.REQUIRED));
  }

  @Test
  void theAcronymIsTheUniqueKey() {
    Course course = Course.create(new CourseId("c1"), "Informática", "inf", ADMIN, NOW);

    assertThat(course.uniqueKey()).isEqualTo(UniqueKey.courseAcronym(" INF "));
  }
}
