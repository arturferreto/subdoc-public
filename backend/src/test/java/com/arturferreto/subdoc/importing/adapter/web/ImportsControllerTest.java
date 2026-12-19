package com.arturferreto.subdoc.importing.adapter.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ImportsControllerTest {

  @Test
  void decodesTheFileNameTheAppsFetchPercentEncodes() {
    assertThat(ImportsController.fileName("Hor%C3%A1rios%202026.csv"))
        .isEqualTo("Horários 2026.csv");
    assertThat(ImportsController.fileName("1+1%20%3D%202.csv")).isEqualTo("1+1 = 2.csv");
  }

  @Test
  void keepsAFileNameThatIsNotPercentEncoded() {
    assertThat(ImportsController.fileName("Turmas 2026.csv")).isEqualTo("Turmas 2026.csv");
    assertThat(ImportsController.fileName("100%.csv")).isEqualTo("100%.csv");
    assertThat(ImportsController.fileName(null)).isNull();
  }

  @Test
  void keepsAFileNameThatWouldDecodeIntoAControlOrFormatCharacter() {
    assertThat(ImportsController.fileName("a%0Ab.csv")).isEqualTo("a%0Ab.csv");
    assertThat(ImportsController.fileName("cod%E2%80%AEvsc.csv")).isEqualTo("cod%E2%80%AEvsc.csv");
  }
}
