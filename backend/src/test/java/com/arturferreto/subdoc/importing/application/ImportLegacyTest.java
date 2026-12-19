package com.arturferreto.subdoc.importing.application;

import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.ANA;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.BIA;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.COURSE;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.FIRST;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.FIRST_YEAR;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.MATH;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.MATH_1;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.PHYSICS;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.PHYSICS_1;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.SECOND;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.arturferreto.subdoc.academic.application.InMemoryAcademicStore;
import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.identity.application.InMemoryIdentityStore;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.Emails;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.User;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.importing.application.ManageImports.JobView;
import com.arturferreto.subdoc.importing.domain.ImportRow;
import com.arturferreto.subdoc.importing.domain.ImportRow.Action;
import com.arturferreto.subdoc.shared.domain.Patch;
import com.arturferreto.subdoc.substitution.application.InMemorySubstitutionStore;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import com.arturferreto.subdoc.substitution.domain.SubstitutionType;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.Test;

class ImportLegacyTest {

  private static final Clock CLOCK =
      Clock.fixed(Instant.parse("2026-10-14T11:30:00Z"), ZoneId.of("America/Sao_Paulo"));
  private static final UserId ROOT = new UserId("root");
  private static final CurrentUser ADMIN = new CurrentUser(ROOT, Role.ADMIN, "root@school.example");
  private static final String LESSON = "ana@school.example;INF;1º Ano;2026;Física;";

  private final InMemoryIdentityStore identity = new InMemoryIdentityStore();
  private final InMemoryAcademicStore academic = new InMemoryAcademicStore();
  private final InMemorySubstitutionStore substitutions = new InMemorySubstitutionStore();
  private final InMemoryImportStore store = new InMemoryImportStore();
  private final ManageImports imports =
      new ManageImports(
          store, List.of(new LegacyImporter(academic, identity, substitutions, CLOCK)), CLOCK);

  {
    academic.add(COURSE);
    academic.add(
        FIRST_YEAR.edit(
            Patch.absent(),
            Patch.absent(),
            Patch.absent(),
            Patch.of(false),
            ROOT,
            CLOCK.instant()));
    List.of(PHYSICS, MATH).forEach(academic::add);
    List.of(PHYSICS_1, MATH_1).forEach(academic::add);
    List.of(FIRST, SECOND).forEach(academic::add);
    Teacher root = new Teacher(ROOT, "Root", Role.ADMIN, true, 0);
    for (Teacher teacher : List.of(ANA, BIA, root)) {
      academic.add(teacher);
      identity.add(
          User.create(
              teacher.id(),
              teacher.name(),
              Emails.POLICY.requireRegistrable(teacher.id().value() + "@school.example"),
              teacher.role(),
              true,
              null,
              CLOCK.instant()));
    }
  }

  @Test
  void anOldOneGoesInAsItEndedWithItsImportAndIsNeitherLockedNorNotified() {
    String[] lines = {
      LESSON
          + "2026-03-02;MORNING;07:30-08:20, 08:20-09:10;ACTIVITY_APPLICATION;bia@school.example;;;;"
          + "COMPLETED;Consulta médica;",
      LESSON
          + "2026-03-03;MORNING;07:30-08:20;ACTIVITY_APPLICATION;;;;;CANCELLED;Viagem;Evento cancelado",
      LESSON
          + "2026-03-04;MORNING;07:30-08:20;CLASS_SWAP;bia@school.example;Matemática;2026-03-05;"
          + "08:20-09:10;COMPLETED;Troca combinada;"
    };
    JobView view = start(lines);
    assertThat(rows(view)).extracting(ImportRow::action).containsOnly(Action.CREATE);

    imports.confirm(ADMIN, view.job().id(), "k1");

    assertThat(substitutions.all())
        .extracting(
            Substitution::date, Substitution::status, Substitution::type, Substitution::origin)
        .containsExactlyInAnyOrder(
            tuple(
                LocalDate.parse("2026-03-02"),
                SubstitutionStatus.COMPLETED,
                SubstitutionType.ACTIVITY_APPLICATION,
                "IMPORT"),
            tuple(
                LocalDate.parse("2026-03-03"),
                SubstitutionStatus.CANCELLED,
                SubstitutionType.ACTIVITY_APPLICATION,
                "IMPORT"),
            tuple(
                LocalDate.parse("2026-03-04"),
                SubstitutionStatus.COMPLETED,
                SubstitutionType.CLASS_SWAP,
                "IMPORT"));
    Substitution first =
        substitutions.all().stream()
            .filter(s -> s.date().equals(LocalDate.parse("2026-03-02")))
            .findFirst()
            .orElseThrow();
    assertThat(first.importJobId()).isEqualTo(view.job().id());
    assertThat(first.lesson().className()).isEqualTo("1º Ano");
    assertThat(first.justification().value()).isEqualTo("Consulta médica");
    assertThat(first.timeSlots()).hasSize(2);
    assertThat(substitutions.locks()).isEmpty();
    assertThat(substitutions.notifications()).isEmpty();

    assertThat(rows(start(lines))).extracting(ImportRow::action).containsOnly(Action.SKIP);
  }

  @Test
  void aDateFromTodayOnAnotherStatusOrABrokenRuleIsAnErrorOfItsLine() {
    JobView view =
        start(
            LESSON
                + "2026-10-14;MORNING;07:30-08:20;ACTIVITY_APPLICATION;bia@school.example;;;;COMPLETED;Hoje;",
            LESSON
                + "2026-03-02;MORNING;07:30-08:20;ACTIVITY_APPLICATION;bia@school.example;;;;CONFIRMED;Aceita;",
            LESSON
                + "2026-03-03;MORNING;07:30-08:20;ACTIVITY_APPLICATION;;;;;COMPLETED;Sem substituto;",
            LESSON
                + "2026-03-04;MORNING;07:30-08:20;ACTIVITY_APPLICATION;ana@school.example;;;;COMPLETED;A mesma;",
            LESSON
                + "2026-03-05;MORNING;07:30-08:20;ACTIVITY_APPLICATION;;;;;CANCELLED;Sem motivo;",
            LESSON
                + "2026-03-06;MORNING;07:30-08:20, 07:30-08:20;ACTIVITY_APPLICATION;bia@school.example;;;;COMPLETED;Repetida;",
            LESSON
                + "2026-03-09;MORNING;11:00-11:50;ACTIVITY_APPLICATION;bia@school.example;;;;COMPLETED;Sem horário;");

    assertThat(errors(rows(view)))
        .containsExactly(
            tuple(2, "date", "DATE_NOT_IN_PAST"),
            tuple(3, "status", "STATUS_NOT_ALLOWED"),
            tuple(4, "substitute_email", "REQUIRED"),
            tuple(5, "substitute_email", "REQUESTER_IS_SUBSTITUTE"),
            tuple(6, "cancellation_reason", "REQUIRED"),
            tuple(7, "time_slots", "INVALID_VALUE"),
            tuple(8, "time_slots", "REFERENCE_NOT_FOUND"));
    assertThat(rows(view).get(1).errors().getFirst().message())
        .isEqualTo("Status CONFIRMED não é aceito: use COMPLETED ou CANCELLED.");
    assertThat(rows(view).get(0).errors().getFirst().message())
        .isEqualTo(
            "A data precisa ser anterior a hoje. As de hoje em diante são registradas pelo app.");
  }

  @Test
  void anOldSwapKeepsTheShapeOfM03OnItsColumns() {
    String swap =
        LESSON + "2026-03-04;MORNING;07:30-08:20;CLASS_SWAP;bia@school.example;Matemática;";
    JobView view =
        start(
            swap + "2026-03-03;08:20-09:10;COMPLETED;Antes;",
            swap + "2026-04-15;08:20-09:10;COMPLETED;Longe;",
            swap + "2026-03-05;07:30-08:20, 08:20-09:10;COMPLETED;Mais horários;",
            swap + "2026-03-04;07:30-08:20;COMPLETED;Junto;",
            swap + "2026-03-31;08:20-09:10;COMPLETED;No limite;");

    assertThat(errors(rows(view)))
        .containsExactly(
            tuple(2, "swap_date", "SWAP_DATE_BEFORE_ORIGINAL"),
            tuple(3, "swap_date", "SWAP_DATE_TOO_FAR"),
            tuple(4, "swap_time_slots", "SWAP_TOO_MANY_TIME_SLOTS"),
            tuple(5, "swap_time_slots", "SWAP_OVERLAPS_ORIGINAL"));
    assertThat(rows(view).get(4).action()).isEqualTo(Action.CREATE);
  }

  private JobView start(String... lines) {
    String header = imports.template("LEGACY_SUBSTITUTIONS").lines().findFirst().orElseThrow();
    return imports.start(
        ADMIN,
        "LEGACY_SUBSTITUTIONS",
        "antigas.csv",
        (header + "\r\n" + String.join("\r\n", lines) + "\r\n").getBytes(StandardCharsets.UTF_8));
  }

  private List<ImportRow> rows(JobView view) {
    return store.rows(view.job().id());
  }

  private static List<Tuple> errors(List<ImportRow> rows) {
    return rows.stream()
        .flatMap(row -> row.errors().stream().map(e -> tuple(row.number(), e.column(), e.code())))
        .toList();
  }
}
