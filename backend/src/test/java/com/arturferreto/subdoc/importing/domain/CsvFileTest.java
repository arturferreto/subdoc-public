package com.arturferreto.subdoc.importing.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.arturferreto.subdoc.importing.domain.CsvFile.Line;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.junit.jupiter.api.Test;

class CsvFileTest {

  private static final List<String> COURSES = List.of("name", "acronym");

  private static List<Line> read(String text, List<String> columns) {
    return CsvFile.read(text.getBytes(StandardCharsets.UTF_8), columns);
  }

  @Test
  void excelsCsvUtf8ComesWithBomSemicolonsQuotesAndBlankLines() {
    List<Line> lines =
        read(
            "\uFEFFname;acronym\r\n"
                + "\"Técnico; em \"\"Química\"\"\";TQ\r\n"
                + ";\r\n"
                + "\"Duas\nlinhas\";DL\r\n",
            COURSES);

    assertThat(lines).extracting(Line::number).containsExactly(2, 4);
    assertThat(lines.get(0).cells())
        .containsEntry("name", "Técnico; em \"Química\"")
        .containsEntry("acronym", "TQ");
    assertThat(lines.get(1).cells()).containsEntry("name", "Duas\nlinhas");
  }

  @Test
  void commasTheHeaderInAnyOrderAndCaseAndBlankCellsAsNull() {
    List<Line> lines = read("ACRONYM , Name\nTI,\n", COURSES);

    assertThat(lines.get(0).cells()).containsEntry("acronym", "TI").containsEntry("name", null);
  }

  @Test
  void aOneColumnFileKeepsItsCommas() {
    List<Line> lines = read("name\r\nMatemática, Física\r\n", List.of("name"));

    assertThat(lines.get(0).cells()).containsEntry("name", "Matemática, Física");
  }

  @Test
  void aCellOverTheCapIsCutOneCharacterOverItAndNeverInHalf() {
    String emoji = "\uD83D\uDE00";
    String cell = "x".repeat(CsvFile.MAX_CELL) + emoji + "y".repeat(10);

    List<Line> lines =
        read("name;acronym\n" + cell + ";TQ\n" + "a".repeat(5_000) + ";TI\n", COURSES);

    assertThat(lines.get(0).cells().get("name")).isEqualTo("x".repeat(CsvFile.MAX_CELL) + emoji);
    assertThat(lines.get(1).cells().get("name")).hasSize(CsvFile.MAX_CELL + 1);
  }

  @Test
  void anInvalidFileAnswersOnTheFileFieldWithTheTextTheAppShows() {
    assertInvalid(
        new byte[] {'n', 'a', 'm', 'e', ';', 'a', 'c', 'r', 'o', 'n', 'y', 'm', '\n', (byte) 0xE9},
        FieldErrorCode.INVALID_FORMAT,
        "O arquivo precisa estar em UTF-8. Salve de novo como CSV UTF-8.");
    assertInvalid(
        bytes("name;acronym\n\"Química;TQ\n"),
        FieldErrorCode.INVALID_FORMAT,
        "O arquivo não é um CSV válido. Salve de novo como CSV UTF-8.");
    assertInvalid(
        bytes("nome;sigla\nQuímica;TQ\n"),
        FieldErrorCode.INVALID_VALUE,
        "As colunas não batem com o modelo. Baixe o modelo e confira os nomes.");
    assertInvalid(
        bytes("name;acronym;active\nQuímica;TQ;\n"),
        FieldErrorCode.INVALID_VALUE,
        "As colunas não batem com o modelo. Baixe o modelo e confira os nomes.");
    assertInvalid(bytes(""), FieldErrorCode.REQUIRED, "O arquivo não tem linhas para importar.");
    assertInvalid(
        bytes("name;acronym\r\n;\r\n"),
        FieldErrorCode.REQUIRED,
        "O arquivo não tem linhas para importar.");
    assertInvalid(
        bytes("name;acronym\nTécnico; Química;TQ\n"),
        FieldErrorCode.INVALID_FORMAT,
        "A linha 2 tem mais colunas que o cabeçalho. Confira as aspas e os separadores.");
    assertThat(read("name;acronym\n" + "Química;TQ\n".repeat(CsvFile.MAX_LINES), COURSES))
        .hasSize(CsvFile.MAX_LINES);
    assertInvalid(
        bytes("name;acronym\n" + "Química;TQ\n".repeat(CsvFile.MAX_LINES + 1)),
        FieldErrorCode.MAX_LENGTH,
        "O arquivo tem mais de 5.000 linhas. Divida em partes menores e envie uma de cada vez.");
  }

  private static byte[] bytes(String text) {
    return text.getBytes(StandardCharsets.UTF_8);
  }

  private static void assertInvalid(byte[] content, FieldErrorCode code, String message) {
    assertThatThrownBy(() -> CsvFile.read(content, COURSES))
        .isInstanceOfSatisfying(
            DomainException.class,
            e ->
                assertThat(e.violations())
                    .extracting(
                        FieldViolation::field, FieldViolation::code, FieldViolation::message)
                    .containsExactly(tuple("file", code, message)));
  }
}
