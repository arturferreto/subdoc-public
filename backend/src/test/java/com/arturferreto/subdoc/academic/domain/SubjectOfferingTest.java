package com.arturferreto.subdoc.academic.domain;

import static com.arturferreto.subdoc.academic.domain.CourseTest.ADMIN;
import static com.arturferreto.subdoc.academic.domain.CourseTest.NOW;
import static com.arturferreto.subdoc.academic.domain.CourseTest.OTHER_ADMIN;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.Patch;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.Instant;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class SubjectOfferingTest {

  private static final Instant LATER = NOW.plusSeconds(60);

  private final Course course = Course.create(new CourseId("c1"), "Informática", "INF", ADMIN, NOW);
  private final SchoolClass schoolClass =
      SchoolClass.create(new ClassId("k1"), course, "1º Ano", 2026, null, ADMIN, NOW);
  private final Subject subject = Subject.create(new SubjectId("s1"), "Física", ADMIN, NOW);

  @Test
  void anOfferingHasADeterministicIdAndCopiesTheNames() {
    SubjectOffering offering = SubjectOffering.create(schoolClass, subject, ADMIN, NOW);

    assertThat(offering.id()).isEqualTo(new SubjectOfferingId("k1__s1"));
    assertThat(offering.courseId()).isEqualTo(course.id());
    assertThat(offering.className()).isEqualTo("1º Ano");
    assertThat(offering.subjectName()).isEqualTo("Física");
    assertThat(offering.audit()).isEqualTo(RecordAudit.created(ADMIN, NOW));
  }

  @Test
  void anInactiveClassOrSubjectTakesNoOffering() {
    SchoolClass inactiveClass =
        schoolClass.edit(
            Patch.absent(), Patch.absent(), Patch.absent(), Patch.of(false), ADMIN, NOW);
    Subject inactiveSubject = subject.edit(Patch.absent(), Patch.of(false), ADMIN, NOW);

    assertCode(
        () -> SubjectOffering.create(inactiveClass, subject, ADMIN, NOW),
        ProblemCode.INACTIVE_REFERENCE);
    assertCode(
        () -> SubjectOffering.create(schoolClass, inactiveSubject, ADMIN, NOW),
        ProblemCode.INACTIVE_REFERENCE);
  }

  @Test
  void offeringAgainReactivatesAnInactiveOfferingWithTheCurrentNames() {
    SubjectOffering inactive =
        SubjectOffering.create(schoolClass, subject, ADMIN, NOW).edit(Patch.of(false), ADMIN, NOW);
    Subject renamed = subject.edit(Patch.of("Física I"), Patch.absent(), ADMIN, NOW);

    SubjectOffering reactivated = inactive.reactivate(schoolClass, renamed, OTHER_ADMIN, LATER);

    assertThat(reactivated.active()).isTrue();
    assertThat(reactivated.subjectName()).isEqualTo("Física I");
    assertThat(reactivated.audit())
        .isEqualTo(new RecordAudit(true, NOW, ADMIN, LATER, OTHER_ADMIN, 3));
  }

  @Test
  void offeringAnActiveOfferingAgainIsADuplicate() {
    SubjectOffering offering = SubjectOffering.create(schoolClass, subject, ADMIN, NOW);

    assertCode(
        () -> offering.reactivate(schoolClass, subject, ADMIN, NOW),
        ProblemCode.DUPLICATE_RESOURCE);
  }

  @Test
  void anEditChangesOnlyTheActiveFlag() {
    SubjectOffering offering = SubjectOffering.create(schoolClass, subject, ADMIN, NOW);

    assertThat(offering.edit(Patch.of(true), ADMIN, NOW)).isSameAs(offering);
    assertThat(offering.edit(Patch.of(false), ADMIN, LATER).audit().version()).isEqualTo(2);
  }

  static void assertCode(ThrowingCallable call, ProblemCode code) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(DomainException.class, ex -> assertThat(ex.code()).isEqualTo(code));
  }
}
