package com.arturferreto.subdoc.shared.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import org.junit.jupiter.api.Test;

class ProblemCodeTest {

  @Test
  void typeIsAKebabCaseUrnWithoutTheInstitutionBrand() {
    assertThat(ProblemCode.SCHEDULE_CONFLICT.type())
        .isEqualTo("urn:subdoc:problem:schedule-conflict");
    assertThat(ProblemCode.NOT_FOUND.type()).isEqualTo("urn:subdoc:problem:not-found");
  }

  @Test
  void domainExceptionCarriesItsCodeAndMessage() {
    DomainException ex = new DomainException(ProblemCode.DATE_IN_PAST, "date is in the past");

    assertThat(ex.code()).isEqualTo(ProblemCode.DATE_IN_PAST);
    assertThat(ex).hasMessage("date is in the past");
  }

  @Test
  void domainExceptionRequiresACode() {
    assertThatNullPointerException().isThrownBy(() -> new DomainException(null, "no code"));
  }
}
