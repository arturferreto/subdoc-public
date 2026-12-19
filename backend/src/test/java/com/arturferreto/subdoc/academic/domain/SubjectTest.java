package com.arturferreto.subdoc.academic.domain;

import static com.arturferreto.subdoc.academic.domain.CourseTest.ADMIN;
import static com.arturferreto.subdoc.academic.domain.CourseTest.NOW;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.Patch;
import org.junit.jupiter.api.Test;

class SubjectTest {

  @Test
  void aSubjectHasARequiredNameOfUpTo120Characters() {
    assertThat(Subject.create(new SubjectId("s1"), " Física ", ADMIN, NOW).name())
        .isEqualTo("Física");
    assertThatThrownBy(() -> Subject.create(new SubjectId("s1"), "x".repeat(121), ADMIN, NOW))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex ->
                assertThat(ex.violations().getFirst().code()).isEqualTo(FieldErrorCode.MAX_LENGTH));
  }

  @Test
  void anEditBumpsTheVersionOnlyWhenSomethingChanged() {
    Subject subject = Subject.create(new SubjectId("s1"), "Física", ADMIN, NOW);

    assertThat(subject.edit(Patch.of("Física"), Patch.of(true), ADMIN, NOW)).isSameAs(subject);
    Subject inactive = subject.edit(Patch.absent(), Patch.of(false), ADMIN, NOW);
    assertThat(inactive.active()).isFalse();
    assertThat(inactive.audit().version()).isEqualTo(2);
    assertThat(inactive.edit(Patch.of("Física I"), Patch.of(true), ADMIN, NOW).audit().version())
        .isEqualTo(3);
  }

  @Test
  void theNameIsTheUniqueKey() {
    assertThat(Subject.create(new SubjectId("s1"), "Banco de Dados", ADMIN, NOW).uniqueKey())
        .isEqualTo(UniqueKey.subjectName("banco  de DADOS"));
  }
}
