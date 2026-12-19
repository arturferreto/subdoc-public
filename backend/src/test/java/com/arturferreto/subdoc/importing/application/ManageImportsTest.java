package com.arturferreto.subdoc.importing.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import com.arturferreto.subdoc.academic.application.FixedSubstitutionReferences;
import com.arturferreto.subdoc.academic.application.InMemoryAcademicStore;
import com.arturferreto.subdoc.academic.application.ManageAcademicTerms;
import com.arturferreto.subdoc.academic.application.ManageCalendarEvents;
import com.arturferreto.subdoc.academic.application.ManageCourses;
import com.arturferreto.subdoc.academic.application.ManageSubjects;
import com.arturferreto.subdoc.academic.application.ManageTimeSlots;
import com.arturferreto.subdoc.academic.domain.AcademicTerm;
import com.arturferreto.subdoc.academic.domain.AcademicTermId;
import com.arturferreto.subdoc.academic.domain.CalendarEvent;
import com.arturferreto.subdoc.academic.domain.Course;
import com.arturferreto.subdoc.academic.domain.CourseId;
import com.arturferreto.subdoc.academic.domain.RecordAudit;
import com.arturferreto.subdoc.academic.domain.Subject;
import com.arturferreto.subdoc.academic.domain.SubjectId;
import com.arturferreto.subdoc.academic.domain.TimeSlot;
import com.arturferreto.subdoc.academic.domain.TimeSlotId;
import com.arturferreto.subdoc.identity.application.CreateUser;
import com.arturferreto.subdoc.identity.application.InMemoryIdentityStore;
import com.arturferreto.subdoc.identity.application.RecordingDeactivationCascade;
import com.arturferreto.subdoc.identity.application.RecordingIdentityProviderAdmin;
import com.arturferreto.subdoc.identity.application.UpdateUser;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.Emails;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.User;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.importing.application.ManageImports.JobView;
import com.arturferreto.subdoc.importing.application.port.ImportStore.Page;
import com.arturferreto.subdoc.importing.domain.CsvFile;
import com.arturferreto.subdoc.importing.domain.ImportJob;
import com.arturferreto.subdoc.importing.domain.ImportJob.Status;
import com.arturferreto.subdoc.importing.domain.ImportRow;
import com.arturferreto.subdoc.importing.domain.ImportRow.Action;
import com.arturferreto.subdoc.importing.domain.ImportType;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.assertj.core.groups.Tuple;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.function.Executable;

class ManageImportsTest {

  private static final Instant CREATED = Instant.parse("2026-10-01T12:00:00Z");
  private static final Instant NOW = Instant.parse("2026-10-14T11:30:00Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneId.of("America/Sao_Paulo"));
  private static final UserId ROOT = new UserId("root");
  private static final CurrentUser ADMIN = new CurrentUser(ROOT, Role.ADMIN, "root@school.example");

  private final InMemoryIdentityStore identity = new InMemoryIdentityStore();
  private final InMemoryAcademicStore academic = new InMemoryAcademicStore();
  private final InMemoryImportStore store = new InMemoryImportStore();
  private final ManageImports imports =
      new ManageImports(
          store,
          List.of(
              new UsersImporter(
                  identity,
                  Emails.POLICY,
                  new CreateUser(identity, Emails.POLICY, CLOCK),
                  new UpdateUser(
                      identity,
                      new RecordingIdentityProviderAdmin(),
                      user -> {},
                      new RecordingDeactivationCascade(),
                      CLOCK),
                  CLOCK),
              new CoursesImporter(
                  academic,
                  new ManageCourses(academic, FixedSubstitutionReferences.NONE, CLOCK),
                  CLOCK),
              new SubjectsImporter(
                  academic,
                  new ManageSubjects(academic, FixedSubstitutionReferences.NONE, CLOCK),
                  CLOCK),
              new TimeSlotsImporter(
                  academic,
                  new ManageTimeSlots(academic, FixedSubstitutionReferences.NONE, CLOCK),
                  CLOCK),
              new CalendarImporter(
                  academic,
                  new ManageAcademicTerms(academic, CLOCK),
                  new ManageCalendarEvents(academic, FixedSubstitutionReferences.NONE, CLOCK),
                  CLOCK)),
          CLOCK);

  {
    identity.add(user("root", "Root", "root@school.example", Role.ADMIN));
    identity.setActiveAdminCount(1);
  }

  @Test
  void eachTypeReadsItsOwnTemplate() {
    for (String type : List.of("USERS", "COURSES", "SUBJECTS", "TIME_SLOTS", "ACADEMIC_CALENDAR")) {
      byte[] template = imports.template(type).getBytes(StandardCharsets.UTF_8);

      JobView view = imports.start(ADMIN, type, "modelo.csv", template);

      assertThat(view.job().totalRows()).as(type).isEqualTo(1);
    }
    assertThat(imports.template("COURSES"))
        .isEqualTo("\uFEFFname;acronym\r\nTécnico em Informática;TI\r\n");
  }

  @Test
  void usersAreCheckedWithTheAllowedDomainsAndAnActiveAdminLeft() {
    JobView view =
        start(
            "USERS",
            "Root;root@school.example;TEACHER",
            "Caio;caio@gmail.com;TEACHER",
            ";dani@school.example;CHEF",
            "Ana Lima;ana@school.example;TEACHER",
            "Ana;ANA@school.example;TEACHER");

    List<ImportRow> rows = rows(view);
    assertThat(errors(rows))
        .containsExactly(
            tuple(2, "role", "LAST_ADMIN"),
            tuple(3, "email", "INVALID_EMAIL_DOMAIN"),
            tuple(4, "name", "REQUIRED"),
            tuple(4, "role", "INVALID_VALUE"),
            tuple(6, "email", "DUPLICATE_IN_FILE"));
    assertThat(rows.get(1).errors().getFirst().message())
        .isEqualTo("O domínio do e-mail não é permitido.");
    assertThat(rows.get(3).action()).isEqualTo(Action.CREATE);
    assertThat(view.job())
        .extracting(ImportJob::totalRows, ImportJob::errorRows, ImportJob::newRows)
        .containsExactly(5, 4, 1);

    assertProblem(
        () -> imports.confirm(ADMIN, view.job().id(), "k1"), ProblemCode.IMPORT_HAS_ERRORS);
    assertThat(identity.findUserIdByEmail("ana@school.example")).isEmpty();
  }

  @Test
  void aListedStudentAddressIsImportedAndAnotherOfItsDomainIsALineError() {
    ManageImports withList =
        new ManageImports(
            store,
            List.of(
                new UsersImporter(
                    identity,
                    Emails.WITH_LISTED_STUDENT,
                    new CreateUser(identity, Emails.WITH_LISTED_STUDENT, CLOCK),
                    new UpdateUser(
                        identity,
                        new RecordingIdentityProviderAdmin(),
                        user -> {},
                        new RecordingDeactivationCascade(),
                        CLOCK),
                    CLOCK)),
            CLOCK);
    String header = withList.template("USERS").lines().findFirst().orElseThrow() + "\r\n";
    String bia = "Bia;Bia@Students.School.Example;ADMIN\r\n";

    JobView both =
        withList.start(
            ADMIN,
            "USERS",
            "USERS.csv",
            bytes(header + bia + "Joao;joao@students.school.example;TEACHER\r\n"));
    assertThat(errors(rows(both))).containsExactly(tuple(3, "email", "INVALID_EMAIL_DOMAIN"));
    assertThat(rows(both).getFirst().action()).isEqualTo(Action.CREATE);

    JobView done =
        withList.confirm(
            ADMIN,
            withList.start(ADMIN, "USERS", "USERS.csv", bytes(header + bia)).job().id(),
            "k1");
    assertThat(done.job().status()).isEqualTo(Status.COMPLETED);
    assertThat(identity.findUserIdByEmail("bia@students.school.example")).isPresent();
    assertThat(identity.findUserIdByEmail("joao@students.school.example")).isEmpty();
  }

  @Test
  void aUsersFileAuthorizesUpdatesNameAndRoleAndDuplicatesNothingWhenSentAgain() {
    identity.add(user("bia", "Bia", "bia@school.example", Role.TEACHER));
    String[] lines = {
      "Ana Lima;ana@school.example;TEACHER",
      "Beatriz Souza;BIA@school.example;ADMIN",
      "Root;root@school.example;ADMIN"
    };
    JobView view = start("USERS", lines);
    assertThat(rows(view))
        .extracting(ImportRow::action)
        .containsExactly(Action.CREATE, Action.UPDATE, Action.SKIP);

    JobView done = imports.confirm(ADMIN, view.job().id(), "k1");

    assertThat(done.job().status()).isEqualTo(Status.COMPLETED);
    assertThat(done.job().persistedRows()).isEqualTo(2);
    assertThat(identity.findUserIdByEmail("ana@school.example")).isPresent();
    assertThat(identity.findUser(new UserId("bia")))
        .get()
        .extracting(User::name, User::role)
        .containsExactly("Beatriz Souza", Role.ADMIN);
    assertThat(identity.activeAdminCount()).isEqualTo(2);

    JobView again = start("USERS", lines);
    assertThat(rows(again)).extracting(ImportRow::action).containsOnly(Action.SKIP);
    imports.confirm(ADMIN, again.job().id(), "k2");
    assertThat(identity.findUsers()).hasSize(3);
  }

  @Test
  void aCourseIsKeyedByItsAcronymAndAnImportUpdatesOnlyItsName() {
    academic.add(Course.create(new CourseId("tq"), "Química", "TQ", ROOT, CREATED));

    JobView invalid =
        start(
            "COURSES",
            "Técnico em Informática;TI",
            "Técnico em Química;tq",
            "Informática;ti",
            ";XX");

    assertThat(rows(invalid))
        .extracting(ImportRow::action)
        .containsExactly(Action.CREATE, Action.UPDATE, null, null);
    assertThat(errors(rows(invalid)))
        .containsExactly(tuple(4, "acronym", "DUPLICATE_IN_FILE"), tuple(5, "name", "REQUIRED"));

    JobView valid = start("COURSES", "Técnico em Informática;TI", "Técnico em Química;tq");
    imports.confirm(ADMIN, valid.job().id(), "k1");

    assertThat(academic.findCourses())
        .extracting(Course::name, Course::acronym)
        .containsExactlyInAnyOrder(
            tuple("Técnico em Informática", "TI"), tuple("Técnico em Química", "TQ"));
    JobView again = start("COURSES", "Técnico em Informática;TI", "Técnico em Química;tq");
    assertThat(rows(again)).extracting(ImportRow::action).containsOnly(Action.SKIP);
  }

  @Test
  void aSubjectAlreadyRegisteredStaysAsItIs() {
    academic.add(Subject.create(new SubjectId("mat"), "Matemática", ROOT, CREATED));

    JobView view = start("SUBJECTS", "MATEMÁTICA", "Física");
    imports.confirm(ADMIN, view.job().id(), "k1");

    assertThat(rows(view))
        .extracting(ImportRow::action)
        .containsExactly(Action.SKIP, Action.CREATE);
    assertThat(academic.findSubjects())
        .extracting(Subject::name)
        .containsExactlyInAnyOrder("Matemática", "Física");
  }

  @Test
  void aTimeSlotIsKeyedByShiftAndTimesAndAnImportUpdatesItsNameAndOrder() {
    academic.add(
        TimeSlot.create(
            new TimeSlotId("m1"), "1º período", "MORNING", "07:30", "08:20", 1, ROOT, CREATED));

    JobView view =
        start(
            "TIME_SLOTS",
            "1º horário;MORNING;07:30;08:20;1",
            "2º horário;MORNING;08:20;09:10;2",
            "3º horário;MORNING;9h10;10:00;3",
            "4º horário;MORNING;10:00;10:50;quarto");

    assertThat(rows(view))
        .extracting(ImportRow::action)
        .containsExactly(Action.UPDATE, Action.CREATE, null, null);
    assertThat(errors(rows(view)))
        .containsExactly(
            tuple(4, "start_time", "INVALID_FORMAT"), tuple(5, "order", "INVALID_FORMAT"));

    JobView valid =
        start("TIME_SLOTS", "1º horário;MORNING;07:30;08:20;1", "2º horário;MORNING;08:20;09:10;2");
    imports.confirm(ADMIN, valid.job().id(), "k1");

    assertThat(academic.findAllTimeSlots())
        .extracting(TimeSlot::name)
        .containsExactlyInAnyOrder("1º horário", "2º horário");
  }

  @Test
  void theCalendarChecksEachLineWithTheTermsAndEventsAboveIt() {
    academic.add(
        new AcademicTerm(
            AcademicTermId.of(2026, 2),
            2026,
            2,
            LocalDate.parse("2026-07-27"),
            LocalDate.parse("2026-12-18"),
            RecordAudit.created(ROOT, CREATED)));
    String term2027 = "TERM;2027;1;2027-02-22;2027-07-09;;";
    String longer2026 = "TERM;2026;2;2026-07-27;2026-12-19;;";
    String recess = "RECESS;;;2027-07-12;2027-07-23;Recesso de inverno;";
    String holiday = "HOLIDAY;;;2027-04-21;2027-04-21;Tiradentes;";

    JobView view =
        start(
            "ACADEMIC_CALENDAR",
            term2027,
            longer2026,
            recess,
            "SCHOOL_SATURDAY;;;2027-07-17;2027-07-17;Reposição;MONDAY",
            "TERM;2027;2;2027-07-01;2027-12-17;;",
            "FERIAS;;;2027-01-04;2027-01-29;Férias;",
            holiday);

    assertThat(rows(view))
        .extracting(ImportRow::action)
        .containsExactly(
            Action.CREATE, Action.UPDATE, Action.CREATE, null, null, null, Action.CREATE);
    assertThat(errors(rows(view)))
        .containsExactly(
            tuple(5, "start_date", "ACADEMIC_TERM_CONFLICT"),
            tuple(6, "start_date", "ACADEMIC_TERM_CONFLICT"),
            tuple(7, "record_type", "INVALID_VALUE"));

    JobView valid = start("ACADEMIC_CALENDAR", term2027, longer2026, recess, holiday);
    imports.confirm(ADMIN, valid.job().id(), "k1");

    assertThat(academic.findAcademicTerms())
        .extracting(term -> term.id().value(), AcademicTerm::endDate)
        .containsExactlyInAnyOrder(
            tuple("2026_2", LocalDate.parse("2026-12-19")),
            tuple("2027_1", LocalDate.parse("2027-07-09")));
    assertThat(academic.findCalendarEvents())
        .extracting(CalendarEvent::description)
        .containsExactlyInAnyOrder("Recesso de inverno", "Tiradentes");
    JobView again = start("ACADEMIC_CALENDAR", term2027, longer2026, recess, holiday);
    assertThat(rows(again)).extracting(ImportRow::action).containsOnly(Action.SKIP);
  }

  @Test
  void aConfirmationCutOffContinuesWhereItStopped() {
    FlakyImporter importer = new FlakyImporter();
    ManageImports flaky = new ManageImports(store, List.of(importer), CLOCK);
    String id =
        flaky.start(ADMIN, "SUBJECTS", "x.csv", bytes("name\r\na\r\nboom\r\nc\r\n")).job().id();

    assertThatThrownBy(() -> flaky.confirm(ADMIN, id, "k1"))
        .isInstanceOf(IllegalStateException.class);
    assertThat(store.findJob(id))
        .get()
        .extracting(ImportJob::status, ImportJob::persistedRows)
        .containsExactly(Status.FAILED, 1);

    JobView done = flaky.confirm(ADMIN, id, "k2");

    assertThat(done.job())
        .extracting(ImportJob::status, ImportJob::persistedRows)
        .containsExactly(Status.COMPLETED, 3);
    assertThat(importer.written).containsExactly("a", "boom", "c");
  }

  @Test
  void repeatingTheKeyOfTheConfirmationReturnsTheJobAndAnotherOneIsRefused() {
    String id = start("SUBJECTS", "Matemática").job().id();
    JobView done = imports.confirm(ADMIN, id, "k1");

    assertThat(imports.confirm(ADMIN, id, "k1").job()).isEqualTo(done.job());
    assertProblem(() -> imports.confirm(ADMIN, id, "k2"), ProblemCode.INVALID_STATUS_TRANSITION);
    assertProblem(() -> imports.confirm(ADMIN, id, null), ProblemCode.INVALID_STATUS_TRANSITION);
    assertThat(academic.findSubjects()).hasSize(1);
  }

  @Test
  void aJobBeingWrittenIsNotConfirmedAgainUntilItsRequestIsGone() {
    ImportJob job = start("SUBJECTS", "Matemática").job();

    store.save(confirmedAt(job, NOW.minus(Duration.ofMinutes(4))), List.of());
    assertProblem(
        () -> imports.confirm(ADMIN, job.id(), "k1"), ProblemCode.INVALID_STATUS_TRANSITION);

    store.save(confirmedAt(job, NOW.minus(ManageImports.ABANDONED).minusSeconds(1)), List.of());
    assertThat(imports.confirm(ADMIN, job.id(), "k1").job().status()).isEqualTo(Status.COMPLETED);
  }

  @Test
  void aCellOverTheCapIsAnErrorOfItsLineEvenWhenCheckedAgain() {
    String id =
        start("COURSES", "x".repeat(CsvFile.MAX_CELL + 500) + ";TQ", "Química;QUI").job().id();

    List<ImportRow> rows = store.rows(id);
    assertThat(errors(rows)).containsExactly(tuple(2, "name", "MAX_LENGTH"));
    assertThat(rows.getFirst().data().get("name")).hasSize(CsvFile.MAX_CELL + 1);
    assertProblem(() -> imports.confirm(ADMIN, id, "k1"), ProblemCode.IMPORT_HAS_ERRORS);
    assertThat(errors(store.rows(id))).containsExactly(tuple(2, "name", "MAX_LENGTH"));
    assertThat(academic.findCourses()).isEmpty();
  }

  @Test
  void aLineThatBecameInvalidAfterTheUploadIsShownAndNothingIsWritten() {
    identity.add(user("bia", "Bia", "bia@school.example", Role.ADMIN));
    identity.setActiveAdminCount(2);
    String id =
        start("USERS", "Root;root@school.example;TEACHER", "Ana Lima;ana@school.example;TEACHER")
            .job()
            .id();
    assertThat(errors(store.rows(id))).isEmpty();
    identity.add(user("bia", "Bia", "bia@school.example", Role.TEACHER));
    identity.setActiveAdminCount(1);

    assertProblem(() -> imports.confirm(ADMIN, id, "k1"), ProblemCode.IMPORT_HAS_ERRORS);

    ImportJob job = store.findJob(id).orElseThrow();
    assertThat(job.status()).isEqualTo(Status.VALIDATED);
    assertThat(job.confirmKey()).isNull();
    assertThat(errors(store.rows(id))).containsExactly(tuple(2, "role", "LAST_ADMIN"));
    assertThat(identity.findUserIdByEmail("ana@school.example")).isEmpty();
  }

  @Test
  void aSecondConfirmationWhileTheFirstChecksIsRefusedAndTheFirstCompletes() {
    List<ProblemCode> refused = new ArrayList<>();
    ManageImports[] manage = new ManageImports[1];
    String[] id = new String[1];
    Importer importer =
        new Importer() {
          private int plans;

          @Override
          public ImportType type() {
            return ImportType.SUBJECTS;
          }

          @Override
          public List<String> columns() {
            return List.of("name");
          }

          @Override
          public List<String> example() {
            return List.of("Matemática");
          }

          @Override
          public List<RowPlan> plan(CurrentUser actor, List<Map<String, String>> lines) {
            if (++plans == 2) {
              try {
                manage[0].confirm(ADMIN, id[0], "k2");
              } catch (DomainException e) {
                refused.add(e.code());
              }
            }
            return lines.stream().map(line -> RowPlan.create(line.get("name"), () -> {})).toList();
          }
        };
    manage[0] = new ManageImports(store, List.of(importer), CLOCK);
    id[0] = manage[0].start(ADMIN, "SUBJECTS", "x.csv", bytes("name\r\nMatemática\r\n")).job().id();

    assertThat(manage[0].confirm(ADMIN, id[0], "k1").job().status()).isEqualTo(Status.COMPLETED);
    assertThat(refused).containsExactly(ProblemCode.INVALID_STATUS_TRANSITION);
  }

  @Test
  void theLinesComeInPagesAndOnlyTheInvalidOnesIfAsked() {
    String id = start("SUBJECTS", "", "A", "", "B", "", "C").job().id();
    JobView job = imports.job(id);
    assertThat(job.preview()).extracting(ImportRow::number).containsExactly(3, 5, 7);

    String withErrors = start("COURSES", ";A", "Bê;B", ";C", ";D").job().id();
    Page first = imports.rows(withErrors, true, null, "2");
    assertThat(first.rows()).extracting(ImportRow::number).containsExactly(2, 4);
    Page second = imports.rows(withErrors, true, first.next().toString(), "2");
    assertThat(second.rows()).extracting(ImportRow::number).containsExactly(5);
    assertThat(second.next()).isNull();

    assertInvalid(
        () -> imports.rows(withErrors, false, null, "101"), "limit", FieldErrorCode.INVALID_VALUE);
    assertInvalid(
        () -> imports.rows(withErrors, false, "x", null), "cursor", FieldErrorCode.INVALID_VALUE);
    assertProblem(() -> imports.job("nobody"), ProblemCode.NOT_FOUND);
    assertProblem(() -> imports.job("../import_jobs"), ProblemCode.NOT_FOUND);
  }

  @Test
  void aMissingTypeOrFileAnswersOnItsField() {
    byte[] file = bytes("name\r\nMatemática\r\n");
    assertInvalid(
        () -> imports.start(ADMIN, null, "x.csv", file), "import_type", FieldErrorCode.REQUIRED);
    assertInvalid(
        () -> imports.start(ADMIN, "NOTHING", "x.csv", file),
        "import_type",
        FieldErrorCode.INVALID_VALUE);
    assertInvalid(
        () -> imports.start(ADMIN, "SUBJECTS", null, null), "file", FieldErrorCode.REQUIRED);
  }

  private static final class FlakyImporter implements Importer {

    private final List<String> written = new ArrayList<>();
    private final Set<String> stored = new HashSet<>();
    private boolean failed;

    @Override
    public ImportType type() {
      return ImportType.SUBJECTS;
    }

    @Override
    public List<String> columns() {
      return List.of("name");
    }

    @Override
    public List<String> example() {
      return List.of("Matemática");
    }

    @Override
    public List<RowPlan> plan(CurrentUser actor, List<Map<String, String>> lines) {
      return lines.stream()
          .map(line -> line.get("name"))
          .map(
              name ->
                  stored.contains(name)
                      ? RowPlan.skip(name)
                      : RowPlan.create(
                          name,
                          () -> {
                            if (name.equals("boom") && !failed) {
                              failed = true;
                              throw new IllegalStateException("Firestore is unavailable");
                            }
                            written.add(name);
                            stored.add(name);
                          }))
          .toList();
    }
  }

  private JobView start(String type, String... lines) {
    String header = imports.template(type).lines().findFirst().orElseThrow();
    return imports.start(
        ADMIN, type, type + ".csv", bytes(header + "\r\n" + String.join("\r\n", lines) + "\r\n"));
  }

  private List<ImportRow> rows(JobView view) {
    return store.rows(view.job().id());
  }

  private static List<Tuple> errors(List<ImportRow> rows) {
    return rows.stream()
        .flatMap(row -> row.errors().stream().map(e -> tuple(row.number(), e.column(), e.code())))
        .toList();
  }

  private static byte[] bytes(String text) {
    return text.getBytes(StandardCharsets.UTF_8);
  }

  private static User user(String id, String name, String email, Role role) {
    return User.create(
        new UserId(id), name, Emails.POLICY.requireRegistrable(email), role, true, null, CREATED);
  }

  private static ImportJob confirmedAt(ImportJob job, Instant updatedAt) {
    return new ImportJob(
        job.id(),
        job.type(),
        Status.CONFIRMED,
        job.fileName(),
        job.totalRows(),
        job.errorRows(),
        job.newRows(),
        job.updateRows(),
        job.persistedRows(),
        "other",
        job.createdById(),
        job.createdAt(),
        updatedAt);
  }

  private static void assertProblem(Executable call, ProblemCode code) {
    assertThatThrownBy(call::execute)
        .isInstanceOfSatisfying(DomainException.class, e -> assertThat(e.code()).isEqualTo(code));
  }

  private static void assertInvalid(Executable call, String field, FieldErrorCode code) {
    assertThatThrownBy(call::execute)
        .isInstanceOfSatisfying(
            DomainException.class,
            e ->
                assertThat(e.violations())
                    .extracting(FieldViolation::field, FieldViolation::code)
                    .containsExactly(tuple(field, code)));
  }
}
