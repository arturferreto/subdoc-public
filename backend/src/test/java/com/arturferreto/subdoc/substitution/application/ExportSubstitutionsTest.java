package com.arturferreto.subdoc.substitution.application;

import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CHEMISTRY_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CLOCK;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.JOAO;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M1;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M3;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MARIA;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MATH_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.inStatus;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.pending;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.substitution.application.ExportSubstitutions.ExportQuery;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore.ExportRow;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;

class ExportSubstitutionsTest {

  private static final LocalDate OCT_07 = LocalDate.parse("2026-10-07");
  private static final LocalDate OCT_14 = LocalDate.parse("2026-10-14");
  private static final LocalDate OCT_21 = LocalDate.parse("2026-10-21");

  private final InMemorySubstitutionStore store = new InMemorySubstitutionStore();
  private final ExportSubstitutions export =
      new ExportSubstitutions(store, new SearchSubstitutions(store, CLOCK));

  private void saved(Substitution s) {
    store.inTransaction(
        tx -> {
          tx.save(s);
          return null;
        });
  }

  private static ExportQuery query(
      String teacher, String type, String includeCancelled, String... statuses) {
    return new ExportQuery(
        null, null, teacher, null, null, null, List.of(statuses), includeCancelled, type);
  }

  private static ExportQuery all() {
    return query(null, null, null);
  }

  private static List<String> ids(List<ExportRow> rows) {
    return rows.stream().map(row -> row.substitution().id().value()).toList();
  }

  @Test
  void everyRowOldestFirstWithTheCancelledByDefaultAndTheJustification() {
    saved(pending("s1", JOAO, CHEMISTRY_2, OCT_14, M1));
    saved(inStatus(pending("s2", MARIA, MATH_2, OCT_07, M3), SubstitutionStatus.CANCELLED, null));
    saved(pending("s3", MARIA, MATH_2, OCT_21, M2));

    List<ExportRow> rows = export.export(all());

    assertThat(ids(rows)).containsExactly("s2", "s1", "s3");
    assertThat(rows.get(1).substitution().justification().value()).isEqualTo("Consulta médica");
    assertThat(rows).extracting(ExportRow::origin).containsOnly("APP");
    assertThat(export.count(all())).isEqualTo(3);
  }

  @Test
  void includeCancelledFalseLeavesThemOutUnlessAStatusIsGiven() {
    saved(pending("s1", JOAO, CHEMISTRY_2, OCT_14, M1));
    saved(inStatus(pending("s2", MARIA, MATH_2, OCT_07, M3), SubstitutionStatus.CANCELLED, null));

    assertThat(ids(export.export(query(null, null, "false")))).containsExactly("s1");
    assertThat(ids(export.export(query(null, null, "false", "CANCELLED")))).containsExactly("s2");
    assertThat(export.count(query(null, null, "false"))).isEqualTo(1);
  }

  @Test
  void theHistoryFiltersApplyAndEveryRowComesWithoutTheReadCapOfAPage() {
    for (int i = 0; i < 620; i++) {
      saved(pending("j" + i, JOAO, CHEMISTRY_2, OCT_07.minusDays(i), M1));
    }
    saved(pending("m1", MARIA, MATH_2, OCT_14, M3));

    assertThat(export.count(all())).isEqualTo(621);
    assertThat(export.export(query("maria", null, null))).hasSize(1);
    assertThat(export.export(query("joao", "ACTIVITY_APPLICATION", null)))
        .hasSize(620)
        .first()
        .satisfies(row -> assertThat(row.substitution().id().value()).isEqualTo("j619"));
  }

  @Test
  void aMalformedParameterAnswersOnItsField() {
    assertThatThrownBy(
            () ->
                export.export(
                    new ExportQuery(
                        "14-10-2026", null, null, null, null, null, List.of(), "yes", null)))
        .isInstanceOfSatisfying(
            DomainException.class,
            e ->
                assertThat(e.violations())
                    .extracting(FieldViolation::field, FieldViolation::code)
                    .containsExactlyInAnyOrder(
                        tuple("include_cancelled", FieldErrorCode.INVALID_VALUE),
                        tuple("date_from", FieldErrorCode.INVALID_FORMAT)));
  }
}
