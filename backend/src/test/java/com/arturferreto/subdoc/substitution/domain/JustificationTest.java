package com.arturferreto.subdoc.substitution.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import org.junit.jupiter.api.Test;

class JustificationTest {

  @Test
  void isRequiredAndNotOnlySpaces() {
    for (String blank : new String[] {null, "", "   ", "\t\n"}) {
      assertThatThrownBy(() -> Justification.of(blank))
          .isInstanceOfSatisfying(
              DomainException.class,
              ex ->
                  assertThat(ex.violations())
                      .extracting(FieldViolation::field, FieldViolation::code)
                      .containsExactly(tuple("justification", FieldErrorCode.REQUIRED)));
    }
  }

  @Test
  void noBreakSpacesFromPastedTextAreSpacesToo() {
    String nbsp = String.valueOf((char) 0x00A0);
    String figure = String.valueOf((char) 0x2007);
    String narrow = String.valueOf((char) 0x202F);
    assertThatThrownBy(() -> Justification.of(nbsp + figure + narrow))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex ->
                assertThat(ex.violations())
                    .extracting(FieldViolation::field, FieldViolation::code)
                    .containsExactly(tuple("justification", FieldErrorCode.REQUIRED)));

    String max = "a".repeat(255);
    assertThat(Justification.of(nbsp + max + narrow).value()).isEqualTo(max);
    assertThat(Justification.of(nbsp + "Consulta" + nbsp + "médica" + figure).value())
        .isEqualTo("Consulta" + nbsp + "médica");
  }

  @Test
  void keepsUpTo255CodePointsWithoutTheSpacesAtTheEnds() {
    String emoji = new String(Character.toChars(0x1F600));
    String max = "á".repeat(200) + emoji.repeat(55);

    assertThat(Justification.of("  " + max + " ").value()).isEqualTo(max);
    assertThatThrownBy(() -> Justification.of(max + "x"))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex ->
                assertThat(ex.violations())
                    .extracting(FieldViolation::field, FieldViolation::code)
                    .containsExactly(tuple("justification", FieldErrorCode.MAX_LENGTH)));
  }
}
