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
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.SECOND_YEAR;
import static com.arturferreto.subdoc.academic.domain.TimetableFixtures.lesson;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import com.arturferreto.subdoc.academic.application.FixedSubstitutionReferences;
import com.arturferreto.subdoc.academic.application.InMemoryAcademicStore;
import com.arturferreto.subdoc.academic.application.ManageClasses;
import com.arturferreto.subdoc.academic.application.ManageSubjectOfferings;
import com.arturferreto.subdoc.academic.application.ManageTeachingSchedules;
import com.arturferreto.subdoc.academic.domain.SchoolClass;
import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.academic.domain.TeachingSchedule;
import com.arturferreto.subdoc.identity.application.InMemoryIdentityStore;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.Emails;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.User;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.importing.application.ManageImports.JobView;
import com.arturferreto.subdoc.importing.domain.ImportRow;
import com.arturferreto.subdoc.importing.domain.ImportRow.Action;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.Test;

class ImportTimetableTest {

  private static final Clock CLOCK =
      Clock.fixed(Instant.parse("2026-10-14T11:30:00Z"), ZoneId.of("America/Sao_Paulo"));
  private static final CurrentUser ADMIN =
      new CurrentUser(new UserId("root"), Role.ADMIN, "root@school.example");

  private final InMemoryIdentityStore identity = new InMemoryIdentityStore();
  private final InMemoryAcademicStore academic = new InMemoryAcademicStore();
  private final InMemoryImportStore store = new InMemoryImportStore();
  private final ManageImports imports =
      new ManageImports(
          store,
          List.of(
              new ClassesImporter(
                  academic,
                  identity,
                  new ManageClasses(academic, FixedSubstitutionReferences.NONE, CLOCK),
                  CLOCK),
              new OfferingsImporter(
                  academic,
                  identity,
                  new ManageSubjectOfferings(academic, FixedSubstitutionReferences.NONE, CLOCK),
                  CLOCK),
              new SchedulesImporter(
                  academic,
                  identity,
                  new ManageTeachingSchedules(academic, FixedSubstitutionReferences.NONE, CLOCK),
                  CLOCK)),
          CLOCK);

  {
    List.of(COURSE).forEach(academic::add);
    List.of(FIRST_YEAR, SECOND_YEAR).forEach(academic::add);
    List.of(PHYSICS, MATH).forEach(academic::add);
    academic.add(PHYSICS_1);
    List.of(FIRST, SECOND).forEach(academic::add);
    for (Teacher teacher : List.of(ANA, BIA)) {
      academic.add(teacher);
      identity.add(
          User.create(
              teacher.id(),
              teacher.name(),
              Emails.POLICY.requireRegistrable(teacher.id().value() + "@school.example"),
              Role.TEACHER,
              true,
              null,
              CLOCK.instant()));
    }
  }

  @Test
  void eachTypeReadsItsOwnTemplate() {
    for (String type : List.of("CLASSES", "SUBJECT_OFFERINGS", "TEACHING_SCHEDULES")) {
      byte[] template = imports.template(type).getBytes(StandardCharsets.UTF_8);

      assertThat(imports.start(ADMIN, type, "modelo.csv", template).job().totalRows())
          .as(type)
          .isEqualTo(1);
    }
  }

  @Test
  void aClassNamesItsCourseByAcronymAndAnImportUpdatesItsSemester() {
    JobView view =
        start(
            "CLASSES",
            "INF;3º Ano;2026;",
            "inf;1º Ano;2026;1",
            "INF;2º Ano;2026;",
            "QUI;1º Ano;2026;",
            "INF;3º ano;2026;");

    assertThat(rows(view))
        .extracting(ImportRow::action)
        .containsExactly(Action.CREATE, Action.UPDATE, Action.SKIP, null, null);
    assertThat(errors(rows(view)))
        .containsExactly(
            tuple(5, "course_acronym", "REFERENCE_NOT_FOUND"),
            tuple(6, "name", "DUPLICATE_IN_FILE"));
    assertThat(rows(view).get(3).errors().getFirst().message())
        .isEqualTo("Curso QUI não existe. Importe Cursos antes ou corrija a sigla.");

    imports.confirm(
        ADMIN, start("CLASSES", "INF;3º Ano;2026;", "INF;1º Ano;2026;1").job().id(), "k1");

    assertThat(academic.findAllClasses())
        .extracting(SchoolClass::name, SchoolClass::semester)
        .containsExactlyInAnyOrder(
            tuple("1º Ano", 1), tuple("2º Ano", null), tuple("3º Ano", null));
  }

  @Test
  void anOfferingAndALessonNameTheirRecordsAndSayWhatToImportFirst() {
    JobView offerings =
        start(
            "SUBJECT_OFFERINGS",
            "INF;1º Ano;2026;Física",
            "INF;2º Ano;2026;Matemática",
            "INF;9º Ano;2026;Física",
            "INF;1º Ano;2026;Química");

    assertThat(rows(offerings))
        .extracting(ImportRow::action)
        .containsExactly(Action.SKIP, Action.CREATE, null, null);
    assertThat(rows(offerings))
        .extracting(row -> row.errors().isEmpty() ? null : row.errors().getFirst().message())
        .containsExactly(
            null,
            null,
            "Turma 9º Ano 2026 não existe. Importe Turmas antes ou corrija o nome e o ano.",
            "Disciplina Química não existe. Importe Disciplinas antes ou corrija o nome.");

    JobView lessons =
        start(
            "TEACHING_SCHEDULES",
            "ana@school.example;INF;1º Ano;2026;Física;MONDAY;MORNING;07:30;08:20;;",
            "nobody@school.example;INF;1º Ano;2026;Física;TUESDAY;MORNING;07:30;08:20;;",
            "bia@school.example;INF;2º Ano;2026;Matemática;MONDAY;MORNING;07:30;08:20;;");

    assertThat(errors(rows(lessons)))
        .containsExactly(
            tuple(3, "teacher_email", "REFERENCE_NOT_FOUND"),
            tuple(4, "subject_name", "REFERENCE_NOT_FOUND"));
    assertThat(rows(lessons).get(2).errors().getFirst().message())
        .isEqualTo("Matemática não é ofertada nesta turma. Importe Ofertas antes.");
  }

  @Test
  void theImportedTimetableKeepsTheM11RulesInTheFileAndAgainstTheDatabase() {
    academic.add(lesson("l1", ANA, PHYSICS_1, FIRST, "MONDAY"));
    academic.add(MATH_1);

    JobView view =
        start(
            "TEACHING_SCHEDULES",
            "ana@school.example;INF;1º Ano;2026;Física;MONDAY;MORNING;07:30;08:20;;",
            "ana@school.example;INF;1º Ano;2026;Matemática;MONDAY;MORNING;07:30;08:20;;",
            "bia@school.example;INF;1º Ano;2026;Matemática;TUESDAY;MORNING;08:20;09:10;;",
            "ana@school.example;INF;1º Ano;2026;Física;TUESDAY;MORNING;08:20;09:10;;",
            "ana@school.example;INF;1º Ano;2026;Física;SATURDAY;MORNING;08:20;09:10;;",
            "ana@school.example;INF;1º Ano;2026;Física;MONDAY;MORNING;11:00;11:50;;");

    assertThat(rows(view))
        .extracting(ImportRow::action)
        .containsExactly(Action.SKIP, null, Action.CREATE, null, null, null);
    assertThat(errors(rows(view)))
        .containsExactly(
            tuple(3, "weekday", "TEACHING_SCHEDULE_CONFLICT"),
            tuple(5, "weekday", "TEACHING_SCHEDULE_CONFLICT"),
            tuple(6, "weekday", "INVALID_VALUE"),
            tuple(7, "start_time", "REFERENCE_NOT_FOUND"));
    assertThat(rows(view).get(5).errors().getFirst().message())
        .isEqualTo(
            "Horário MORNING (manhã) 11:00–11:50 não existe. Importe Horários antes ou corrija o"
                + " turno e as horas.");

    JobView valid =
        start(
            "TEACHING_SCHEDULES",
            "ana@school.example;INF;1º Ano;2026;Física;MONDAY;MORNING;07:30;08:20;;2026-12-18",
            "bia@school.example;INF;1º Ano;2026;Matemática;TUESDAY;MORNING;08:20;09:10;;");
    assertThat(rows(valid))
        .extracting(ImportRow::action)
        .containsExactly(Action.UPDATE, Action.CREATE);
    imports.confirm(ADMIN, valid.job().id(), "k1");

    assertThat(academic.findAllLessons())
        .extracting(TeachingSchedule::teacherId, TeachingSchedule::validUntil)
        .containsExactlyInAnyOrder(
            tuple(ANA.id(), LocalDate.parse("2026-12-18")), tuple(BIA.id(), null));
  }

  @Test
  void aLessonIsFoundByItsCanonicalStartAndAnotherFormIsAnErrorNeverAnOverlapWithItself() {
    TeachingSchedule monday =
        academic.add(lesson("l1", ANA, PHYSICS_1, FIRST, "MONDAY", "2026-08-03", null));
    assertThat(TeachingSchedule.startOf("MONDAY", "2026-08-03")).isEqualTo(monday.start());

    JobView view =
        start(
            "TEACHING_SCHEDULES",
            "ana@school.example;INF;1º Ano;2026;Física;MONDAY;MORNING;07:30;08:20;2026-08-03;",
            "ana@school.example;INF;1º Ano;2026;Física;monday;MORNING;07:30;08:20;2026-08-03;");

    assertThat(rows(view)).extracting(ImportRow::action).containsExactly(Action.SKIP, null);
    assertThat(errors(rows(view))).containsExactly(tuple(3, "weekday", "INVALID_VALUE"));
  }

  private JobView start(String type, String... lines) {
    String header = imports.template(type).lines().findFirst().orElseThrow();
    return imports.start(
        ADMIN,
        type,
        type + ".csv",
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
