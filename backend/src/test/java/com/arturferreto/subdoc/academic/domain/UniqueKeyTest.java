package com.arturferreto.subdoc.academic.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arturferreto.subdoc.shared.domain.Texts;
import org.junit.jupiter.api.Test;

class UniqueKeyTest {

  private static final String NBSP = String.valueOf((char) 0x00A0);
  private static final String NARROW_NBSP = String.valueOf((char) 0x202F);
  private static final String FIGURE_SPACE = String.valueOf((char) 0x2007);
  private static final String IDEOGRAPHIC_SPACE = String.valueOf((char) 0x3000);

  @Test
  void caseAndExtraSpacesDoNotMatter() {
    assertThat(UniqueKey.normalize("  Banco \t de\n  DADOS ")).isEqualTo("banco de dados");
  }

  @Test
  void unicodeSpacesCountAsSpaces() {
    assertThat(UniqueKey.normalize("ADS" + NBSP)).isEqualTo("ads");
    assertThat(
            UniqueKey.normalize(
                IDEOGRAPHIC_SPACE + "Banco" + NARROW_NBSP + "de" + FIGURE_SPACE + "dados" + NBSP))
        .isEqualTo("banco de dados");
    assertThat(Texts.strip(NBSP + IDEOGRAPHIC_SPACE + " x " + FIGURE_SPACE)).isEqualTo("x");
  }

  @Test
  void composedAndDecomposedAccentsAreTheSameKey() {
    String decomposed = "Fi" + String.valueOf((char) 0x0301) + "sica";
    String composed = "F" + String.valueOf((char) 0x00ED) + "sica";

    assertThat(decomposed).isNotEqualTo(composed);
    assertThat(UniqueKey.normalize(decomposed)).isEqualTo(UniqueKey.normalize(composed));
  }

  @Test
  void accentsStillMatter() {
    assertThat(UniqueKey.normalize("Física")).isNotEqualTo(UniqueKey.normalize("Fisica"));
  }

  @Test
  void eachRuleHasItsOwnKind() {
    assertThat(UniqueKey.courseAcronym("INF")).isNotEqualTo(UniqueKey.subjectName("INF"));
    assertThat(UniqueKey.className(new CourseId("c1"), "A", 2026).value()).isEqualTo("c1|2026|a");
  }

  @Test
  void idsRefuseSlashesAndTooLongValues() {
    assertThat(CourseId.parse("a/b")).isEmpty();
    assertThat(ClassId.parse("x".repeat(65))).isEmpty();
    assertThat(SubjectId.parse(null)).isEmpty();
    assertThat(SubjectId.parse("s-1_a")).isPresent();
    assertThatThrownBy(() -> new CourseId("")).isInstanceOf(IllegalArgumentException.class);
  }
}
