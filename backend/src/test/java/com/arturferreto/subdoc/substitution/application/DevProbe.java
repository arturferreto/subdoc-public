package com.arturferreto.subdoc.substitution.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.arturferreto.subdoc.academic.application.ManageClasses;
import com.arturferreto.subdoc.academic.application.ManageClasses.NewClass;
import com.arturferreto.subdoc.academic.application.ManageCourses;
import com.arturferreto.subdoc.academic.application.ManageCourses.NewCourse;
import com.arturferreto.subdoc.academic.application.ManageSubjectOfferings;
import com.arturferreto.subdoc.academic.application.ManageSubjectOfferings.NewSubjectOffering;
import com.arturferreto.subdoc.academic.application.ManageSubjects;
import com.arturferreto.subdoc.academic.application.ManageSubjects.NewSubject;
import com.arturferreto.subdoc.academic.application.ManageTeachingSchedules;
import com.arturferreto.subdoc.academic.application.ManageTeachingSchedules.NewTeachingSchedule;
import com.arturferreto.subdoc.academic.application.ManageTimeSlots;
import com.arturferreto.subdoc.academic.application.ManageTimeSlots.NewTimeSlot;
import com.arturferreto.subdoc.academic.domain.Course;
import com.arturferreto.subdoc.academic.domain.SchoolClass;
import com.arturferreto.subdoc.academic.domain.Subject;
import com.arturferreto.subdoc.academic.domain.SubjectOffering;
import com.arturferreto.subdoc.academic.domain.TimeSlot;
import com.arturferreto.subdoc.identity.application.CreateUser;
import com.arturferreto.subdoc.identity.application.CreateUser.NewUser;
import com.arturferreto.subdoc.identity.application.UpdateUser;
import com.arturferreto.subdoc.identity.application.UpdateUser.UserPatch;
import com.arturferreto.subdoc.identity.application.port.IdentityStore;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.User;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.importing.application.ManageImports;
import com.arturferreto.subdoc.importing.domain.ImportJob;
import com.arturferreto.subdoc.notification.application.port.PushSender;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.substitution.application.CreateSubstitution.NewSubstitution;
import com.arturferreto.subdoc.substitution.application.CreateSubstitution.SwapInput;
import com.arturferreto.subdoc.substitution.application.ExportSubstitutions.ExportQuery;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import com.arturferreto.subdoc.substitution.domain.SubstitutionType;
import com.google.cloud.Timestamp;
import com.google.cloud.firestore.BulkWriter;
import com.google.cloud.firestore.CollectionReference;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.convention.TestBean;

@SpringBootTest(
    properties = {
      "app.auth.allowed-email-domains=${PROBE_ALLOWED_DOMAINS:probe.invalid}",
      "app.push.sender=log"
    })
@EnabledIfEnvironmentVariable(named = "SUBDOC_DEV_PROBE", matches = "[a-z0-9-]+-dev")
class DevProbe {

  private static final int ITERATIONS = Integer.getInteger("probe.iterations", 5);
  private static final int TEACHERS = Integer.getInteger("probe.teachers", 30);
  private static final int LINES = Integer.getInteger("probe.lines", 5_000);

  private static final boolean SCHEDULES_ONLY = Boolean.getBoolean("probe.schedulesOnly");

  private static final String DOMAIN = "probe.invalid";

  private static final List<String> RECORDS =
      List.of(
          "users",
          "substitutions",
          "import_jobs",
          "maintenance_tasks",
          "teaching_schedules",
          "subject_offerings",
          "classes",
          "subjects",
          "courses",
          "time_slots");

  private static final Set<String> NESTED = Set.of("substitutions", "import_jobs");

  private static final Set<String> NAMED =
      Set.of("users", "classes", "subjects", "courses", "time_slots");

  private static final List<String> CENSUS =
      List.of(
          "users",
          "teacher_directory",
          "user_authorizations",
          "substitutions",
          "import_jobs",
          "maintenance_tasks",
          "teaching_schedules",
          "subject_offerings",
          "classes",
          "subjects",
          "courses",
          "time_slots",
          "notifications",
          "unique_keys",
          "schedule_locks",
          "grid_locks");

  private static final List<String> GROUPS = List.of("events", "private", "releases", "rows");

  @TestBean FirebaseApp firebaseApp;

  static FirebaseApp firebaseApp() {
    return FirebaseApp.initializeApp(
        FirebaseOptions.builder()
            .setProjectId(System.getenv("SUBDOC_DEV_PROBE"))
            .setCredentials(new GcloudCredentials())
            .build(),
        "probe-" + UUID.randomUUID());
  }

  @Autowired private Firestore firestore;
  @Autowired private Clock clock;
  @Autowired private IdentityStore identity;
  @Autowired private CreateUser createUser;
  @Autowired private UpdateUser updateUser;
  @Autowired private ManageCourses courses;
  @Autowired private ManageClasses classes;
  @Autowired private ManageSubjects subjects;
  @Autowired private ManageSubjectOfferings offerings;
  @Autowired private ManageTimeSlots timeSlots;
  @Autowired private ManageTeachingSchedules lessons;
  @Autowired private CreateSubstitution create;
  @Autowired private AnswerSubstitution answer;
  @Autowired private UpdateSubstitution update;
  @Autowired private CancelSubstitution cancel;
  @Autowired private SubstitutionTick tick;
  @Autowired private SubstitutionStore store;
  @Autowired private ExportSubstitutions export;
  @Autowired private ManageImports imports;
  @Autowired private PushSender pushSender;

  private static final String PAST_RUN = System.getenv("PROBE_CLEANUP_RUN");

  private final String run =
      PAST_RUN != null
          ? PAST_RUN
          : "zzp" + Long.toString(System.currentTimeMillis() % 2_176_782_336L, 36);

  private final Set<String> creators = new HashSet<>();

  private final List<String> report = new ArrayList<>();
  private final Timestamp started =
      PAST_RUN != null
          ? Timestamp.parseTimestamp(System.getenv("PROBE_CLEANUP_SINCE"))
          : Timestamp.now();
  private CurrentUser admin;
  private Course course;
  private Subject physics;
  private Subject math;
  private TimeSlot slotA;
  private TimeSlot slotB;
  private TimeSlot slotC;
  private int userCount;
  private int classCount;
  private int activeAdmins;
  private LocalDate monday =
      LocalDate.of(2099, 1, 1).with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY));

  private record Requester(CurrentUser actor, SchoolClass schoolClass, SubjectOffering offering) {}

  @Test
  void probe() throws Exception {
    assertThat(pushSender.getClass().getSimpleName()).isEqualTo("LoggingPushSender");
    report.add("Dev probe " + run + " on " + System.getenv("SUBDOC_DEV_PROBE"));
    long counter = adminCount();
    Map<String, Long> before = census();
    try {
      if (PAST_RUN != null) {
        adopt();
      } else if (SCHEDULES_ONLY) {
        roundTrip();
        seed();
        schedules();
      } else {
        roundTrip();
        seed();
        sameLessonTwice();
        sameSubstituteForTwo();
        acceptanceAgainstChangeOfSubstitute();
        dependentAgainstCancellationOfItsSwap();
        deactivationAgainstDesignation();
        tickAgainstEdit();
        twoDemotionsAtOnce();
        overlappingLessonsAtOnce();
        lightLoad();
        if (LINES > 0) {
          importsAndExport();
        }
      }
    } finally {
      try {
        cleanup();
      } finally {
        Map<String, Long> after = census();
        List<String> changed =
            before.keySet().stream()
                .filter(name -> !before.get(name).equals(after.get(name)))
                .map(name -> name + " " + before.get(name) + " → " + after.get(name))
                .toList();
        report.add("CENSUS before the run: " + before);
        report.add(
            changed.isEmpty()
                ? "CENSUS after the cleanup: the same counts"
                : "CENSUS after the cleanup, changed: " + String.join(", ", changed));
        report.add("ADMIN counter before %d, after %d".formatted(counter, adminCount()));
        Files.write(Path.of("target", "dev-probe-report.txt"), report, StandardCharsets.UTF_8);
        report.forEach(line -> System.out.println("PROBE " + line));
      }
    }
  }

  private void roundTrip() throws Exception {
    List<Long> times = new ArrayList<>();
    for (int i = 0; i < 20; i++) {
      long start = System.nanoTime();
      firestore.document("system/admin_stats").get().get();
      times.add(millis(start));
    }
    report.add("ROUND TRIP of one read from this machine: " + percentiles(times));
  }

  private void seed() {
    CurrentUser bootstrap = new CurrentUser(new UserId(run + "-boot"), Role.ADMIN, email("boot"));
    creators.add(bootstrap.id().value());
    admin = user(bootstrap, "adm", Role.ADMIN);
    course = courses.create(admin, new NewCourse("Probe " + run, run.toUpperCase()));
    physics = subjects.create(admin, new NewSubject("Física " + run));
    math = subjects.create(admin, new NewSubject("Matemática " + run));
    slotA = timeSlots.create(admin, new NewTimeSlot(run + " A", "EVENING", "23:00", "23:09", 91));
    slotB = timeSlots.create(admin, new NewTimeSlot(run + " B", "EVENING", "23:10", "23:19", 92));
    slotC = timeSlots.create(admin, new NewTimeSlot(run + " C", "EVENING", "23:20", "23:29", 93));
  }

  private String email(String id) {
    return run + "-" + id + "@" + DOMAIN;
  }

  private CurrentUser user(CurrentUser by, String id, Role role) {
    User user = createUser.create(by, new NewUser(run + " " + id, email(id), role, true));
    creators.add(user.id().value());
    if (role == Role.ADMIN) {
      activeAdmins++;
    }
    return new CurrentUser(user.id(), role, email(id));
  }

  private CurrentUser teacher() {
    return user(admin, "t" + userCount++, Role.TEACHER);
  }

  private SchoolClass schoolClass() {
    return classes.create(
        admin, new NewClass(course.id().value(), run + " R" + classCount++, 2099, null));
  }

  private SubjectOffering offering(SchoolClass schoolClass, Subject subject) {
    return offerings.create(
        admin, new NewSubjectOffering(schoolClass.id().value(), subject.id().value()));
  }

  private Object lesson(
      CurrentUser teacher, SubjectOffering offering, TimeSlot slot, DayOfWeek day) {
    return lessons.create(
        admin,
        new NewTeachingSchedule(
            teacher.id().value(),
            offering.id().value(),
            slot.id().value(),
            day.name(),
            null,
            null));
  }

  private Requester requester(TimeSlot slot) {
    CurrentUser teacher = teacher();
    SchoolClass schoolClass = schoolClass();
    SubjectOffering offering = offering(schoolClass, physics);
    lesson(teacher, offering, slot, DayOfWeek.MONDAY);
    return new Requester(teacher, schoolClass, offering);
  }

  private LocalDate nextMonday() {
    monday = monday.plusWeeks(2);
    return monday;
  }

  private Substitution create(
      Requester requester, LocalDate date, TimeSlot slot, CurrentUser substitute) {
    return create(
        requester.actor(),
        requester.offering(),
        date,
        slot,
        substitute,
        SubstitutionType.ACTIVITY_APPLICATION,
        null);
  }

  private Substitution create(
      CurrentUser actor,
      SubjectOffering offering,
      LocalDate date,
      TimeSlot slot,
      CurrentUser substitute,
      SubstitutionType type,
      SwapInput swap) {
    return create.create(
        actor,
        null,
        new NewSubstitution(
            null,
            offering.id().value(),
            date.toString(),
            List.of(slot.id().value()),
            "Probe",
            type.name(),
            swap == null ? true : null,
            substitute == null ? null : substitute.id().value(),
            swap));
  }

  private void sameLessonTwice() throws Exception {
    Requester requester = requester(slotA);
    for (int i = 0; i < ITERATIONS; i++) {
      LocalDate date = nextMonday();
      List<Object> results =
          atOnce(
              List.of(
                  () -> create(requester, date, slotA, null),
                  () -> create(requester, date, slotA, null)));
      assertThat(successes(results)).as("§41, iteration %d: %s", i, results).isEqualTo(1);
    }
    passed("§41 the same lesson twice at once: exactly one created");
  }

  private void sameSubstituteForTwo() throws Exception {
    Requester first = requester(slotA);
    Requester second = requester(slotA);
    CurrentUser substitute = teacher();
    for (int i = 0; i < ITERATIONS; i++) {
      LocalDate date = nextMonday();
      List<Object> results =
          atOnce(
              List.of(
                  () -> create(first, date, slotA, substitute),
                  () -> create(second, date, slotA, substitute)));
      assertThat(successes(results)).as("substitute, iteration %d: %s", i, results).isEqualTo(1);
    }
    passed("the same substitute designated by two at once: exactly one");
  }

  private void acceptanceAgainstChangeOfSubstitute() throws Exception {
    Requester requester = requester(slotA);
    CurrentUser first = teacher();
    CurrentUser second = teacher();
    for (int i = 0; i < ITERATIONS; i++) {
      Substitution s = create(requester, nextMonday(), slotA, first);
      String id = s.id().value();
      List<Object> results =
          atOnce(
              List.of(
                  () -> answer.accept(first, id, s.version()),
                  () ->
                      update.changeSubstitute(admin, id, s.version(), second.id().value(), true)));
      assertThat(successes(results))
          .as("accept × change, iteration %d: %s", i, results)
          .isEqualTo(1);
    }
    passed("acceptance × change of substitute: exactly one");
  }

  private void dependentAgainstCancellationOfItsSwap() throws Exception {
    Requester requester = requester(slotA);
    CurrentUser other = teacher();
    SubjectOffering mathematics = offering(requester.schoolClass(), math);
    lesson(other, mathematics, slotB, DayOfWeek.MONDAY);
    for (int i = 0; i < ITERATIONS; i++) {
      LocalDate date = nextMonday();
      Substitution swap =
          create(
              requester.actor(),
              requester.offering(),
              date,
              slotA,
              null,
              SubstitutionType.CLASS_SWAP,
              new SwapInput(
                  other.id().value(),
                  mathematics.id().value(),
                  date.plusWeeks(1).toString(),
                  List.of(slotB.id().value())));
      String id = swap.id().value();
      long version = answer.accept(other, id, swap.version()).substitution().version();
      List<Object> results =
          atOnce(
              List.of(
                  () ->
                      create(
                          other,
                          mathematics,
                          date,
                          slotA,
                          null,
                          SubstitutionType.ACTIVITY_APPLICATION,
                          null),
                  () -> cancel.cancel(requester.actor(), id, version, "Probe")));
      assertThat(successes(results))
          .as("S2 × cancel S1, iteration %d: %s", i, results)
          .isEqualTo(1);
      Substitution s1 = store.find(swap.id()).orElseThrow();
      if (results.get(0) instanceof Substitution) {
        assertThat(s1.status()).isEqualTo(SubstitutionStatus.CONFIRMED);
        assertThat(s1.dependents()).hasSize(1);
      } else {
        assertThat(s1.status()).isEqualTo(SubstitutionStatus.CANCELLED);
      }
    }
    passed("a dependent S2 × the cancellation of its swap S1: never both, index intact");
  }

  private void deactivationAgainstDesignation() throws Exception {
    Requester requester = requester(slotA);
    for (int i = 0; i < ITERATIONS; i++) {
      CurrentUser target = teacher();
      Substitution s = create(requester, nextMonday(), slotA, null);
      long version = identity.findUser(target.id()).orElseThrow().version();
      List<Object> results =
          atOnce(
              List.of(
                  () ->
                      update.changeSubstitute(
                          admin, s.id().value(), s.version(), target.id().value(), true),
                  () ->
                      updateUser.update(
                          admin,
                          target.id(),
                          version,
                          new UserPatch(Optional.empty(), Optional.empty(), Optional.of(false)))));
      Substitution after = store.find(s.id()).orElseThrow();
      assertThat(after.substitute() == null || !after.substitute().id().equals(target.id()))
          .as("an inactive substitute, iteration %d: %s", i, results)
          .isTrue();
    }
    passed("deactivation × designation of the same person: never an inactive substitute");
  }

  private void tickAgainstEdit() throws Exception {
    Requester requester = requester(slotA);
    CurrentUser substitute = teacher();
    LocalDate past = LocalDate.now(clock).minusDays(7);
    for (int i = 0; i < ITERATIONS; i++) {
      Substitution created = create(requester, nextMonday(), slotA, substitute);
      Substitution confirmed =
          answer.accept(substitute, created.id().value(), created.version()).substitution();
      Substitution due = dated(confirmed, past);
      store.inTransaction(
          tx -> {
            tx.save(due);
            return null;
          });
      String text = "Probe " + i;
      List<Object> results =
          atOnce(
              List.of(
                  () -> tick.complete(due.id()),
                  () ->
                      update.updateJustification(
                          requester.actor(), due.id().value(), due.version(), text, null)));
      Substitution after = store.find(due.id()).orElseThrow();
      assertThat(after.status())
          .as("tick × edit, iteration %d: %s", i, results)
          .isEqualTo(SubstitutionStatus.COMPLETED);
      if (!(results.get(1) instanceof Throwable)) {
        assertThat(after.justification().value()).as("the edit was lost").isEqualTo(text);
      }
    }
    passed("tick × edit: always completed, and an accepted edit is never lost");
  }

  private void twoDemotionsAtOnce() throws Exception {
    UserPatch demote = new UserPatch(Optional.empty(), Optional.of(Role.TEACHER), Optional.empty());
    for (int i = 0; i < ITERATIONS; i++) {
      CurrentUser first = user(admin, "a" + userCount++, Role.ADMIN);
      CurrentUser second = user(admin, "a" + userCount++, Role.ADMIN);
      long before = adminCount();
      long firstVersion = identity.findUser(first.id()).orElseThrow().version();
      long secondVersion = identity.findUser(second.id()).orElseThrow().version();
      List<Object> results =
          atOnce(
              List.of(
                  () -> updateUser.update(first, second.id(), secondVersion, demote),
                  () -> updateUser.update(second, first.id(), firstVersion, demote)));
      long demoted =
          Stream.of(first, second)
              .filter(a -> identity.findUser(a.id()).orElseThrow().role() != Role.ADMIN)
              .count();
      activeAdmins -= (int) demoted;
      assertThat(adminCount())
          .as("ADMIN counter, iteration %d: %s", i, results)
          .isEqualTo(before - demoted);
    }
    passed("§7 two ADMINs demoting each other at once: the ADMIN counter stays exact");
  }

  private void overlappingLessonsAtOnce() throws Exception {
    for (int i = 0; i < ITERATIONS; i++) {
      CurrentUser teacher = teacher();
      SubjectOffering first = offering(schoolClass(), physics);
      SubjectOffering second = offering(schoolClass(), physics);
      List<Object> results =
          atOnce(
              List.of(
                  () -> lesson(teacher, first, slotC, DayOfWeek.TUESDAY),
                  () -> lesson(teacher, second, slotC, DayOfWeek.TUESDAY)));
      assertThat(successes(results)).as("M-11, iteration %d: %s", i, results).isEqualTo(1);
    }
    passed("M-11 two overlapping lessons saved at once: exactly one");
  }

  private void lightLoad() throws Exception {
    List<Requester> ring = new ArrayList<>();
    for (int i = 0; i < TEACHERS; i++) {
      ring.add(requester(i % 2 == 0 ? slotA : slotB));
    }
    ConcurrentLinkedQueue<Long> creates = new ConcurrentLinkedQueue<>();
    ConcurrentLinkedQueue<Long> accepts = new ConcurrentLinkedQueue<>();
    long refused = 0;
    for (int round = 0; round < 3; round++) {
      LocalDate date = nextMonday();
      List<Callable<Object>> calls = new ArrayList<>();
      for (int i = 0; i < ring.size(); i++) {
        Requester requester = ring.get(i);
        CurrentUser substitute = ring.get((i + 1) % ring.size()).actor();
        TimeSlot slot = i % 2 == 0 ? slotA : slotB;
        calls.add(
            () -> {
              Substitution s = timed(creates, () -> create(requester, date, slot, substitute));
              return timed(accepts, () -> answer.accept(substitute, s.id().value(), s.version()));
            });
      }
      refused += atOnce(calls).stream().filter(r -> r instanceof Throwable).count();
    }
    report.add(
        "LOAD %d teachers at once, 3 rounds: create %s; accept %s; refused %d"
            .formatted(TEACHERS, percentiles(creates), percentiles(accepts), refused));
  }

  private void importsAndExport() throws Exception {
    String acronym = course.acronym();
    IntFunction<String> offering =
        i -> acronym + ";" + run + " T" + i + ";2099;Disciplina " + run + " " + i;
    timedImport(
        "USERS", "name;email;role", i -> run + " u" + i + ";" + email("u" + i) + ";TEACHER");
    timedImport("COURSES", "name;acronym", i -> "Curso " + run + " " + i + ";" + acronym + "C" + i);
    timedImport("SUBJECTS", "name", i -> "Disciplina " + run + " " + i);
    timedImport(
        "CLASSES",
        "course_acronym;name;year;semester",
        i -> acronym + ";" + run + " T" + i + ";2099;");
    timedImport("SUBJECT_OFFERINGS", "course_acronym;class_name;class_year;subject_name", offering);
    timedImport(
        "TEACHING_SCHEDULES",
        "teacher_email;course_acronym;class_name;class_year;subject_name;weekday;shift;"
            + "start_time;end_time;valid_from;valid_until",
        i -> email("u" + i) + ";" + offering.apply(i) + ";WEDNESDAY;EVENING;23:20;23:29;;");
    for (int year : List.of(2001, 2002)) {
      timedImport(
          "LEGACY_SUBSTITUTIONS",
          "requester_email;course_acronym;class_name;class_year;subject_name;date;shift;"
              + "time_slots;substitution_type;substitute_email;swap_subject_name;swap_date;"
              + "swap_time_slots;status;justification;cancellation_reason",
          i ->
              email("u" + i)
                  + ";"
                  + offering.apply(i)
                  + ";"
                  + LocalDate.of(year, 1, 1).plusDays(i % 365)
                  + ";EVENING;23:20-23:29;ACTIVITY_APPLICATION;"
                  + email("u" + (i + 1) % LINES)
                  + ";;;;COMPLETED;Probe;");
    }
    Runtime runtime = Runtime.getRuntime();
    System.gc();
    long heap = runtime.totalMemory() - runtime.freeMemory();
    long start = System.nanoTime();
    int rows =
        export
            .export(
                new ExportQuery(
                    "2001-01-01",
                    "2002-12-31",
                    null,
                    course.id().value(),
                    null,
                    null,
                    List.of(),
                    null,
                    null))
            .size();
    long took = millis(start);
    heap = runtime.totalMemory() - runtime.freeMemory() - heap;
    assertThat(rows).isEqualTo(2 * LINES);
    report.add(
        "EXPORT %d rows: read in %d ms, heap about %d MiB more".formatted(rows, took, heap >> 20));
  }

  private void schedules() {
    assertThat(LINES % 5).as("probe.lines must be a multiple of 5").isZero();
    int teachers = LINES / 5;
    List<String> weekdays = List.of("MONDAY", "TUESDAY", "WEDNESDAY", "THURSDAY", "FRIDAY");
    String acronym = course.acronym();
    IntFunction<String> offering = i -> acronym + ";" + run + " T" + i + ";2099;" + physics.name();
    timedImport(
        "USERS",
        "name;email;role",
        teachers,
        i -> run + " u" + i + ";" + email("u" + i) + ";TEACHER");
    timedImport(
        "CLASSES",
        "course_acronym;name;year;semester",
        teachers,
        i -> acronym + ";" + run + " T" + i + ";2099;");
    timedImport(
        "SUBJECT_OFFERINGS",
        "course_acronym;class_name;class_year;subject_name",
        teachers,
        offering);
    timedImport(
        "TEACHING_SCHEDULES",
        "teacher_email;course_acronym;class_name;class_year;subject_name;weekday;shift;"
            + "start_time;end_time;valid_from;valid_until",
        LINES,
        i ->
            email("u" + i % teachers)
                + ";"
                + offering.apply(i % teachers)
                + ";"
                + weekdays.get(i / teachers)
                + ";EVENING;23:20;23:29;;");
  }

  private void timedImport(String type, String header, IntFunction<String> line) {
    timedImport(type, header, LINES, line);
  }

  private void timedImport(String type, String header, int lines, IntFunction<String> line) {
    StringBuilder file = new StringBuilder(header).append("\r\n");
    for (int i = 0; i < lines; i++) {
      file.append(line.apply(i)).append("\r\n");
    }
    long start = System.nanoTime();
    ManageImports.JobView job =
        imports.start(admin, type, run + ".csv", file.toString().getBytes(StandardCharsets.UTF_8));
    long upload = millis(start);
    assertThat(job.job().errorRows()).as("%s: %s", type, job.preview()).isZero();
    start = System.nanoTime();
    ManageImports.JobView done =
        imports.confirm(admin, job.job().id(), UUID.randomUUID().toString());
    long confirm = millis(start);
    assertThat(done.job().status()).as(type).isEqualTo(ImportJob.Status.COMPLETED);
    report.add(
        "IMPORT %s %d lines: upload %d ms, confirm %d ms (%.1f ms per line)"
            .formatted(type, lines, upload, confirm, (double) confirm / lines));
  }

  private void adopt() throws Exception {
    assertThat(run).matches("zzp[a-z0-9]{6,}");
    creators.add(run + "-boot");
    int users = 0;
    for (DocumentSnapshot doc :
        firestore
            .collection("users")
            .whereGreaterThanOrEqualTo("email", run + "-")
            .whereLessThan("email", run + ".")
            .get()
            .get()) {
      if (doc.getString("email").endsWith("@" + DOMAIN)) {
        creators.add(doc.getId());
        users++;
      }
    }
    for (DocumentSnapshot job :
        firestore.collection("import_jobs").whereEqualTo("file_name", run + ".csv").get().get()) {
      if (job.getString("created_by_id") != null) {
        creators.add(job.getString("created_by_id"));
      }
    }
    for (DocumentSnapshot request :
        firestore
            .collection("substitutions")
            .whereGreaterThanOrEqualTo("created_at", started)
            .get()
            .get()) {
      String writer = request.getString("created_by_id");
      String date = request.getString("substitution_date");
      if (writer != null
          && date != null
          && date.compareTo("2099") >= 0
          && !firestore.document("users/" + writer).get().get().exists()) {
        creators.add(writer);
      }
    }
    long realAdmins =
        firestore
            .collection("users")
            .whereEqualTo("role", "ADMIN")
            .whereEqualTo("is_active", true)
            .get()
            .get()
            .getDocuments()
            .stream()
            .filter(doc -> !doc.getString("email").startsWith(run + "-"))
            .count();
    activeAdmins = Math.toIntExact(adminCount() - realAdmins);
    assertThat(activeAdmins).as("ADMIN counter below the real ADMINs").isNotNegative();
    report.add(
        "ADOPTED %s since %s: %d users, %d writers, %d ADMIN in the counter above the real ones"
            .formatted(run, started, users, creators.size(), activeAdmins));
  }

  private void cleanup() throws Exception {
    long start = System.nanoTime();
    Set<String> ids = new HashSet<>(creators);
    List<DocumentReference> plain = new ArrayList<>();
    List<DocumentReference> nested = new ArrayList<>();
    List<DocumentReference> users = new ArrayList<>();
    Set<String> substitutions = new HashSet<>();
    for (String collection : RECORDS) {
      for (DocumentSnapshot doc : ofTheRun(collection, "created_by_id")) {
        String email = collection.equals("users") ? doc.getString("email") : "";
        if (NAMED.contains(collection) && !doc.getString("name").contains(run)
            || collection.equals("users")
                && !(email.startsWith(run + "-") && email.endsWith("@" + DOMAIN))) {
          throw new IllegalStateException("Not of the run: " + doc.getReference().getPath());
        }
        ids.add(doc.getId());
        if (collection.equals("substitutions")) {
          substitutions.add(doc.getId());
        }
        if (collection.equals("users")) {
          users.add(doc.getReference());
          users.add(firestore.document("teacher_directory/" + doc.getId()));
          users.add(firestore.document("user_authorizations/" + email));
        } else {
          (NESTED.contains(collection) ? nested : plain).add(doc.getReference());
        }
      }
    }
    notifications(substitutions).forEach(doc -> plain.add(doc.getReference()));
    for (DocumentSnapshot doc : firestore.collection("unique_keys").get().get()) {
      if (ids.contains(doc.getString("owner_id"))) {
        plain.add(doc.getReference());
      }
    }
    for (String locks : List.of("schedule_locks", "grid_locks")) {
      for (DocumentReference ref : firestore.collection(locks).listDocuments()) {
        String[] parts = ref.getId().split("_");
        if (parts.length == 3 && ids.contains(parts[1])) {
          plain.add(ref);
        }
      }
    }
    for (DocumentReference ref : nested) {
      deleteTree(ref);
    }
    for (List<DocumentReference> refs : List.of(plain, users)) {
      try (BulkWriter writer = firestore.bulkWriter()) {
        refs.forEach(writer::delete);
      }
    }
    long left = notifications(substitutions).size();
    for (String collection : RECORDS) {
      left += ofTheRun(collection, "created_by_id").size();
    }
    report.add(
        "CLEANUP %d documents (and their subcollections) in %d ms, %d left"
            .formatted(plain.size() + nested.size() + users.size(), millis(start), left));
    assertThat(left).as("documents of the run left; ADMIN counter not given back").isZero();
    if (activeAdmins > 0) {
      int added = activeAdmins;
      DocumentReference stats = firestore.document("system/admin_stats");
      firestore
          .runTransaction(
              tx -> {
                tx.update(
                    stats,
                    "active_admin_count",
                    tx.get(stats).get().getLong("active_admin_count") - added);
                return null;
              })
          .get();
      report.add("ADMIN counter -" + added);
    }
  }

  private void deleteTree(DocumentReference ref) throws Exception {
    for (CollectionReference subcollection : ref.listCollections()) {
      List<QueryDocumentSnapshot> page;
      do {
        page = subcollection.limit(500).get().get().getDocuments();
        try (BulkWriter writer = firestore.bulkWriter()) {
          page.forEach(doc -> writer.delete(doc.getReference()));
        }
      } while (!page.isEmpty());
    }
    ref.delete().get();
  }

  private List<DocumentSnapshot> ofTheRun(String collection, String field) throws Exception {
    List<DocumentSnapshot> docs = new ArrayList<>();
    for (List<String> chunk : chunks(creators)) {
      docs.addAll(
          firestore.collection(collection).whereIn(field, chunk).get().get().getDocuments());
    }
    return docs;
  }

  private List<DocumentSnapshot> notifications(Set<String> substitutions) throws Exception {
    List<DocumentSnapshot> docs = new ArrayList<>();
    for (DocumentSnapshot doc :
        firestore
            .collection("notifications")
            .whereGreaterThanOrEqualTo("created_at", started)
            .get()
            .get()) {
      if (creators.contains(doc.getString("user_id"))
          || substitutions.contains(doc.getString("substitution_id"))) {
        docs.add(doc);
      }
    }
    return docs;
  }

  private Map<String, Long> census() throws Exception {
    Map<String, Long> counts = new TreeMap<>();
    for (String name : CENSUS) {
      counts.put(name, firestore.collection(name).count().get().get().getCount());
    }
    for (String group : GROUPS) {
      counts.put("*/" + group, firestore.collectionGroup(group).count().get().get().getCount());
    }
    return counts;
  }

  private long adminCount() throws Exception {
    Long count = firestore.document("system/admin_stats").get().get().getLong("active_admin_count");
    return count == null ? -1 : count;
  }

  private static Substitution dated(Substitution s, LocalDate date) {
    return new Substitution(
        s.id(),
        s.requester(),
        s.substitute(),
        s.createdBy(),
        s.updatedById(),
        s.lesson(),
        date,
        s.timeSlots(),
        s.justification(),
        s.type(),
        s.status(),
        s.activityDeclaredById(),
        s.activityDeclaredAt(),
        s.createdAt(),
        s.updatedAt(),
        s.version(),
        s.cancellation(),
        s.reopening(),
        s.confirmation(),
        s.review(),
        s.classSwap(),
        s.dependents(),
        s.reliesOnIds(),
        s.importJobId(),
        s.leave());
  }

  private static List<Object> atOnce(List<? extends Callable<?>> calls) throws Exception {
    CountDownLatch start = new CountDownLatch(1);
    List<Future<?>> futures = new ArrayList<>();
    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
      for (Callable<?> call : calls) {
        futures.add(
            executor.submit(
                () -> {
                  start.await();
                  return call.call();
                }));
      }
      start.countDown();
    }
    List<Object> results = new ArrayList<>();
    for (Future<?> future : futures) {
      try {
        results.add(future.get());
      } catch (ExecutionException e) {
        if (!(e.getCause() instanceof DomainException)) {
          throw e;
        }
        results.add(e.getCause());
      }
    }
    return results;
  }

  private static long successes(List<Object> results) {
    return results.stream().filter(result -> !(result instanceof Throwable)).count();
  }

  private static <T> T timed(Collection<Long> times, Supplier<T> call) {
    long start = System.nanoTime();
    try {
      return call.get();
    } finally {
      times.add(millis(start));
    }
  }

  private static String percentiles(Collection<Long> times) {
    List<Long> sorted = times.stream().sorted().toList();
    if (sorted.isEmpty()) {
      return "none";
    }
    return "p50 %d ms, p95 %d ms, max %d ms (%d calls)"
        .formatted(
            sorted.get(sorted.size() / 2),
            sorted.get((int) Math.ceil(sorted.size() * 0.95) - 1),
            sorted.getLast(),
            sorted.size());
  }

  private static long millis(long start) {
    return (System.nanoTime() - start) / 1_000_000;
  }

  private static List<List<String>> chunks(Collection<String> values) {
    List<String> all = List.copyOf(values);
    List<List<String>> chunks = new ArrayList<>();
    for (int i = 0; i < all.size(); i += 30) {
      chunks.add(all.subList(i, Math.min(all.size(), i + 30)));
    }
    return chunks;
  }

  private void passed(String race) {
    report.add("RACE " + race + " (" + ITERATIONS + " iterations)");
  }
}
