package com.arturferreto.subdoc.substitution.adapter.web;

import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.ADMIN;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CAMPUS;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CHEMISTRY_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.JOAO;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M1;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MARIA;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MARIA_ON_FRIDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.NOW;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.WEDNESDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.inStatus;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.swap;
import static org.assertj.core.api.Assertions.assertThat;

import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore.ExportRow;
import com.arturferreto.subdoc.substitution.domain.Justification;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import com.arturferreto.subdoc.substitution.domain.SubstitutionType;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.ResourceBundleMessageSource;

class SubstitutionsCsvTest {

  private static final ResourceBundleMessageSource MESSAGES = new ResourceBundleMessageSource();

  static {
    MESSAGES.setBasename("i18n/messages");
    MESSAGES.setDefaultEncoding("UTF-8");
    MESSAGES.setFallbackToSystemLocale(false);
  }

  private static Substitution activity(String justification) {
    return inStatus(
        Substitution.create(
            new SubstitutionId("s1"),
            JOAO,
            JOAO,
            MARIA,
            CHEMISTRY_2,
            WEDNESDAY,
            List.of(M1, M2),
            Justification.of(justification),
            SubstitutionType.ACTIVITY_APPLICATION,
            true,
            NOW),
        SubstitutionStatus.CONFIRMED,
        MARIA);
  }

  private static List<String> lines(String csv) {
    return List.of(csv.substring(1).split("\r\n"));
  }

  @Test
  void utf8WithBomSemicolonsAndTheHeaderInPortuguese() {
    String csv = SubstitutionsCsv.of(List.of(), MESSAGES, CAMPUS);

    assertThat(csv).startsWith("\uFEFF").endsWith("\r\n");
    assertThat(lines(csv))
        .containsExactly(
            "Solicitante;Substituto;Curso;Turma;Disciplina;Data;Horários;Modalidade;Status;"
                + "Justificativa;Criada em;Atualizada em;Confirmada por;Cancelada por;"
                + "Motivo do cancelamento;Revisão necessária;Origem;Professor da troca;"
                + "Disciplina da troca;Data da troca;Horários da troca");
  }

  @Test
  void aRowHasTheNamesOfTheTimeTheLabelsAndTheLocalTimes() {
    String csv =
        SubstitutionsCsv.of(
            List.of(new ExportRow(activity("Consulta médica"), "APP")), MESSAGES, CAMPUS);

    assertThat(lines(csv).get(1))
        .isEqualTo(
            "João Silva;Maria Souza;Técnico em Informática;2º Ano;Química;14/10/2026;"
                + "08:20–09:10, 09:10–10:00;Aplicação de atividades;Confirmada;Consulta médica;"
                + "14/10/2026 10:00;14/10/2026 10:00;Maria Souza;;;Não;Aplicativo;;;;");
  }

  @Test
  void aCellIsQuotedWhenItMustAndAFormulaNeverRuns() {
    String csv =
        SubstitutionsCsv.of(
            List.of(new ExportRow(activity("=HYPERLINK(\"x\";\"y\")"), "APP")), MESSAGES, CAMPUS);

    assertThat(lines(csv).get(1)).contains(";\"'=HYPERLINK(\"\"x\"\";\"\"y\"\")\";");
    assertThat(SubstitutionsCsv.cell("+55 54")).isEqualTo("'+55 54");
    assertThat(SubstitutionsCsv.cell("-1")).isEqualTo("'-1");
    assertThat(SubstitutionsCsv.cell("@soma")).isEqualTo("'@soma");
    assertThat(SubstitutionsCsv.cell("\tx")).isEqualTo("'\tx");
    assertThat(SubstitutionsCsv.cell("linha 1\nlinha 2")).isEqualTo("\"linha 1\nlinha 2\"");
    assertThat(SubstitutionsCsv.cell("sem nada")).isEqualTo("sem nada");
  }

  @Test
  void aSwapFillsItsColumnsAndACancellationItsReason() {
    Substitution confirmedSwap =
        inStatus(
            swap("s2", CHEMISTRY_2, WEDNESDAY, MARIA_ON_FRIDAY, M1),
            SubstitutionStatus.CONFIRMED,
            MARIA);
    Substitution cancelled = activity("Consulta médica").cancel(ADMIN, true, "Aula suspensa", NOW);
    Substitution automatic = activity("Consulta médica").requesterDeactivated(ADMIN.id(), NOW);

    List<String> rows =
        lines(
            SubstitutionsCsv.of(
                List.of(
                    new ExportRow(confirmedSwap, "APP"),
                    new ExportRow(cancelled, "IMPORT"),
                    new ExportRow(automatic, "APP")),
                MESSAGES,
                CAMPUS));

    assertThat(rows.get(1))
        .contains(";Troca de aulas;Confirmada;Congresso;")
        .endsWith(";Aplicativo;Maria Souza;Matemática;16/10/2026;10:20–11:10");
    assertThat(rows.get(2))
        .contains(";Cancelada;")
        .contains(";Ana Admin;Aula suspensa;Não;Importação;");
    assertThat(rows.get(3))
        .contains(";Cancelada;")
        .contains(";;Solicitante com o cadastro desativado;");
  }
}
