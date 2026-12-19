package com.arturferreto.subdoc.academic.adapter.web;

import static com.arturferreto.subdoc.identity.domain.Emails.email;
import static org.assertj.core.api.Assertions.assertThat;

import com.arturferreto.subdoc.academic.application.FixedSubstitutionReferences;
import com.arturferreto.subdoc.academic.application.GetRecordDeactivationImpact;
import com.arturferreto.subdoc.academic.application.InMemoryAcademicStore;
import com.arturferreto.subdoc.academic.application.ListTeacherScheduleOccurrences;
import com.arturferreto.subdoc.academic.application.ManageAcademicTerms;
import com.arturferreto.subdoc.academic.application.ManageCalendarEvents;
import com.arturferreto.subdoc.academic.application.ManageClasses;
import com.arturferreto.subdoc.academic.application.ManageCourses;
import com.arturferreto.subdoc.academic.application.ManageSubjectOfferings;
import com.arturferreto.subdoc.academic.application.ManageSubjects;
import com.arturferreto.subdoc.academic.application.ManageTeachingSchedules;
import com.arturferreto.subdoc.academic.application.ManageTimeSlots;
import com.arturferreto.subdoc.academic.domain.ClassId;
import com.arturferreto.subdoc.academic.domain.Course;
import com.arturferreto.subdoc.academic.domain.CourseId;
import com.arturferreto.subdoc.academic.domain.SchoolClass;
import com.arturferreto.subdoc.academic.domain.Subject;
import com.arturferreto.subdoc.academic.domain.SubjectId;
import com.arturferreto.subdoc.academic.domain.SubjectOffering;
import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.academic.domain.TimeSlot;
import com.arturferreto.subdoc.academic.domain.TimeSlotId;
import com.arturferreto.subdoc.identity.application.InMemoryIdentityStore;
import com.arturferreto.subdoc.identity.application.ResolveCurrentUser;
import com.arturferreto.subdoc.identity.application.port.IdTokenVerifier;
import com.arturferreto.subdoc.identity.domain.Emails;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.User;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.identity.domain.VerifiedIdentity;
import com.arturferreto.subdoc.platform.security.SecurityConfig;
import com.arturferreto.subdoc.platform.web.problem.Problems;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.assertj.MockMvcTester;
import org.springframework.test.web.servlet.assertj.MvcTestResult;

@WebMvcTest(
    controllers = {
      CoursesController.class,
      ClassesController.class,
      SubjectsController.class,
      SubjectOfferingsController.class,
      TimeSlotsController.class,
      AcademicCalendarController.class,
      TeachingSchedulesController.class,
      ScheduleOccurrencesController.class
    },
    excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class)
@Import({SecurityConfig.class, Problems.class, AcademicControllersTest.Fakes.class})
class AcademicControllersTest {

  private static final Instant NOW = Instant.parse("2026-10-14T11:30:00Z");
  private static final String ADMIN = "Bearer uid-root|root@school.example|root";
  private static final String TEACHER = "Bearer uid-ana|ana@school.example|ana";
  private static final String MERGE_PATCH = "application/merge-patch+json";

  @Autowired private MockMvcTester mvc;
  @Autowired private InMemoryIdentityStore users;
  @Autowired private InMemoryAcademicStore store;

  @BeforeEach
  void seed() {
    store.clear();
    users.add(user("root", Role.ADMIN).login("uid-root", null, NOW));
    users.add(user("ana", Role.TEACHER).login("uid-ana", null, NOW));
  }

  @Test
  void theWriteBeyondSixtyInAMinuteIsA429WithRetryAfter() {
    users.add(user("rui", Role.ADMIN).login("uid-rui", null, NOW));
    MvcTestResult result = null;
    for (int i = 0; i <= 60; i++) {
      result =
          mvc.post()
              .uri("/v1/subjects")
              .header("Authorization", "Bearer uid-rui|rui@school.example|rui")
              .contentType(MediaType.APPLICATION_JSON)
              .content("{\"name\":\"Disciplina " + i + "\"}")
              .exchange();
    }

    assertThat(result).hasStatus(HttpStatus.TOO_MANY_REQUESTS);
    assertThat(result).headers().hasValue("Retry-After", "60");
    assertThat(result).bodyJson().extractingPath("$.code").isEqualTo("RATE_LIMITED");
    assertThat(store.findSubjects()).hasSize(60);
  }

  @Test
  void aBodyOverOneMegabyteIsA400OnBody() {
    MvcTestResult result = post("/v1/subjects", "{\"name\":\"" + "x".repeat(1024 * 1024) + "\"}");

    assertThat(result).hasStatus(HttpStatus.BAD_REQUEST);
    assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("body");
    assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("MAX_LENGTH");
  }

  @Test
  void anAdminCreatesACourse() {
    MvcTestResult result = post("/v1/courses", "{\"name\":\" Informática \",\"acronym\":\"INF\"}");

    assertThat(result).hasStatus(HttpStatus.CREATED);
    assertThat(result).headers().containsHeader("Location");
    assertThat(result).bodyJson().extractingPath("$.name").isEqualTo("Informática");
    assertThat(result).bodyJson().extractingPath("$.acronym").isEqualTo("INF");
    assertThat(result).bodyJson().extractingPath("$.is_active").isEqualTo(true);
    assertThat(result).bodyJson().extractingPath("$.version").isEqualTo(1);
    assertThat(result).bodyJson().extractingPath("$.created_at").isEqualTo("2026-10-14T11:30:00Z");
  }

  @Test
  void aTeacherCannotWriteRecords() {
    MvcTestResult result =
        mvc.post()
            .uri("/v1/subjects")
            .header("Authorization", TEACHER)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"name\":\"Física\"}")
            .exchange();

    assertProblem(result, HttpStatus.FORBIDDEN, "FORBIDDEN");
    assertThat(store.keys()).isEmpty();
  }

  @Test
  void fieldErrorsPointToTheFields() {
    MvcTestResult result = post("/v1/courses", "{\"name\":\"\"}");

    assertProblem(result, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
    assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("name");
    assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("REQUIRED");
    assertThat(result).bodyJson().extractingPath("$.errors[1].field").isEqualTo("acronym");
  }

  @Test
  void serverOnlyFieldsAreUnknownFields() {
    MvcTestResult result = post("/v1/subjects", "{\"name\":\"Física\",\"version\":3}");

    assertProblem(result, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
    assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("version");
    assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("UNKNOWN_FIELD");
  }

  @Test
  void aWrongTypeIsAnInvalidValue() {
    store.add(course("c1", "INF"));

    MvcTestResult result =
        post("/v1/classes", "{\"course_id\":\"c1\",\"name\":\"1º Ano\",\"year\":\"next\"}");

    assertProblem(result, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
    assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("year");
    assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("INVALID_VALUE");
  }

  @Test
  void aDuplicateIsAConflict() {
    store.add(course("c1", "INF"));

    MvcTestResult result = post("/v1/courses", "{\"name\":\"Outro\",\"acronym\":\"inf\"}");

    assertProblem(result, HttpStatus.CONFLICT, "DUPLICATE_RESOURCE");
  }

  @Test
  void aClassIsCreatedWithTheCourseName() {
    store.add(course("c1", "INF"));

    MvcTestResult result =
        post(
            "/v1/classes",
            "{\"course_id\":\"c1\",\"name\":\"1º Ano\",\"year\":2026,\"semester\":null}");

    assertThat(result).hasStatus(HttpStatus.CREATED);
    assertThat(result).bodyJson().extractingPath("$.course_id").isEqualTo("c1");
    assertThat(result).bodyJson().extractingPath("$.course_name").isEqualTo("Course INF");
    assertThat(result).bodyJson().extractingPath("$.year").isEqualTo(2026);
    assertThat(result).bodyJson().extractingPath("$.semester").isNull();
  }

  @Test
  void anInactiveCourseIsAnInactiveReference() {
    store.add(course("c1", "INF"));
    patch("/v1/courses/c1", "\"1\"", "{\"is_active\":false}");

    MvcTestResult result =
        post("/v1/classes", "{\"course_id\":\"c1\",\"name\":\"1º Ano\",\"year\":2026}");

    assertProblem(result, HttpStatus.CONFLICT, "INACTIVE_REFERENCE");
  }

  @Test
  void aPatchChangesOnlyTheSentFields() {
    store.add(course("c1", "INF"));

    MvcTestResult result = patch("/v1/courses/c1", "\"1\"", "{\"name\":\"Informática\"}");

    assertThat(result).hasStatus(HttpStatus.OK);
    assertThat(result).bodyJson().extractingPath("$.name").isEqualTo("Informática");
    assertThat(result).bodyJson().extractingPath("$.acronym").isEqualTo("INF");
    assertThat(result).bodyJson().extractingPath("$.version").isEqualTo(2);
  }

  @Test
  void theCourseOfAClassCannotChange() {
    store.add(course("c1", "INF"));
    store.add(
        SchoolClass.create(
            new ClassId("k1"), course("c1", "INF"), "1º Ano", 2026, null, null, NOW));

    MvcTestResult result =
        patch("/v1/classes/k1", "\"1\"", "{\"course_id\":\"c2\",\"year\":\"x\"}");

    assertProblem(result, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
    assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("course_id");
    assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("UNKNOWN_FIELD");
    assertThat(result).bodyJson().extractingPath("$.errors[1].field").isEqualTo("year");
  }

  @Test
  void aSemesterSentAsNullClearsIt() {
    store.add(course("c1", "INF"));
    store.add(
        SchoolClass.create(new ClassId("k1"), course("c1", "INF"), "Turma A", 2026, 1, null, NOW));

    MvcTestResult result = patch("/v1/classes/k1", "\"1\"", "{\"semester\":null}");

    assertThat(result).hasStatus(HttpStatus.OK);
    assertThat(result).bodyJson().extractingPath("$.semester").isNull();
  }

  @Test
  void aPatchNeedsTheCurrentVersion() {
    store.add(Subject.create(new SubjectId("s1"), "Física", null, NOW));

    assertProblem(
        patch("/v1/subjects/s1", null, "{\"name\":\"x\"}"),
        HttpStatus.PRECONDITION_REQUIRED,
        "PRECONDITION_REQUIRED");
    assertProblem(
        patch("/v1/subjects/s1", "\"2\"", "{\"name\":\"x\"}"),
        HttpStatus.PRECONDITION_FAILED,
        "VERSION_MISMATCH");
    assertProblem(
        patch("/v1/subjects/ghost", "\"1\"", "{\"name\":\"x\"}"),
        HttpStatus.NOT_FOUND,
        "NOT_FOUND");
    assertProblem(
        patch("/v1/subjects/s1", "\"1\"", "{\"is_active\":null}"),
        HttpStatus.BAD_REQUEST,
        "VALIDATION_ERROR");
    assertProblem(
        patch("/v1/subjects/s1", "\"1\"", "[]"), HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
  }

  @Test
  void theDeactivationImpactIsZeroAndNotCached() {
    store.add(course("c1", "INF"));
    store.add(Subject.create(new SubjectId("s1"), "Física", null, NOW));
    store.add(
        SchoolClass.create(
            new ClassId("k1"), course("c1", "INF"), "1º Ano", 2026, null, null, NOW));

    for (String path : new String[] {"/v1/courses/c1", "/v1/classes/k1", "/v1/subjects/s1"}) {
      MvcTestResult result =
          mvc.get().uri(path + "/deactivation-impact").header("Authorization", ADMIN).exchange();

      assertThat(result).hasStatus(HttpStatus.OK);
      assertThat(result).bodyJson().extractingPath("$.future_substitutions_count").isEqualTo(0);
      assertThat(result).headers().hasValue("Cache-Control", "no-store");
    }
    MvcTestResult missing =
        mvc.get()
            .uri("/v1/classes/" + "x".repeat(65) + "/deactivation-impact")
            .header("Authorization", ADMIN)
            .exchange();
    assertThat(missing).hasStatus(HttpStatus.NOT_FOUND);
  }

  @Test
  void anOfferingIsCreatedAndThenADuplicate() {
    store.add(course("c1", "INF"));
    store.add(
        SchoolClass.create(
            new ClassId("k1"), course("c1", "INF"), "1º Ano", 2026, null, null, NOW));
    store.add(Subject.create(new SubjectId("s1"), "Física", null, NOW));

    MvcTestResult offering =
        post("/v1/subject-offerings", "{\"class_id\":\"k1\",\"subject_id\":\"s1\"}");

    assertThat(offering).hasStatus(HttpStatus.CREATED);
    assertThat(offering).headers().hasValue("Location", "/v1/subject-offerings/k1__s1");
    assertThat(offering).bodyJson().extractingPath("$.class_name").isEqualTo("1º Ano");
    assertThat(offering).bodyJson().extractingPath("$.subject_name").isEqualTo("Física");
    assertThat(offering).bodyJson().extractingPath("$.course_id").isEqualTo("c1");
    assertProblem(
        post("/v1/subject-offerings", "{\"class_id\":\"k1\",\"subject_id\":\"s1\"}"),
        HttpStatus.CONFLICT,
        "DUPLICATE_RESOURCE");
    MvcTestResult impact =
        mvc.get()
            .uri("/v1/subject-offerings/k1__s1/deactivation-impact")
            .header("Authorization", ADMIN)
            .exchange();
    assertThat(impact).bodyJson().extractingPath("$.future_substitutions_count").isEqualTo(0);
  }

  @Test
  void anActivePatchNeedsIsActive() {
    store.add(course("c1", "INF"));
    store.add(
        SchoolClass.create(
            new ClassId("k1"), course("c1", "INF"), "1º Ano", 2026, null, null, NOW));
    store.add(Subject.create(new SubjectId("s1"), "Física", null, NOW));
    post("/v1/subject-offerings", "{\"class_id\":\"k1\",\"subject_id\":\"s1\"}");

    MvcTestResult empty = patch("/v1/subject-offerings/k1__s1", "\"1\"", "{}");
    MvcTestResult deactivated =
        patch("/v1/subject-offerings/k1__s1", "\"1\"", "{\"is_active\":false}");

    assertProblem(empty, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
    assertThat(empty).bodyJson().extractingPath("$.errors[0].field").isEqualTo("is_active");
    assertThat(empty).bodyJson().extractingPath("$.errors[0].code").isEqualTo("REQUIRED");
    assertThat(deactivated).hasStatus(HttpStatus.OK);
    assertThat(deactivated).bodyJson().extractingPath("$.is_active").isEqualTo(false);
  }

  @Test
  void reactivatingAnOfferingOfAnInactiveSubjectIsAnInactiveReference() {
    store.add(course("c1", "INF"));
    store.add(
        SchoolClass.create(
            new ClassId("k1"), course("c1", "INF"), "1º Ano", 2026, null, null, NOW));
    store.add(Subject.create(new SubjectId("s1"), "Física", null, NOW));
    post("/v1/subject-offerings", "{\"class_id\":\"k1\",\"subject_id\":\"s1\"}");
    patch("/v1/subject-offerings/k1__s1", "\"1\"", "{\"is_active\":false}");
    patch("/v1/subjects/s1", "\"1\"", "{\"is_active\":false}");

    MvcTestResult result = patch("/v1/subject-offerings/k1__s1", "\"2\"", "{\"is_active\":true}");

    assertProblem(result, HttpStatus.CONFLICT, "INACTIVE_REFERENCE");
  }

  @Test
  void aTimeSlotIsCreatedAndItsTimesMakeANewVersionOnceUsed() {
    String body =
        "{\"name\":\"1º período\",\"shift\":\"MORNING\",\"start_time\":\"07:30\",\"end_time\":\"08:20\",\"order\":1}";
    MvcTestResult created = post("/v1/time-slots", body);

    assertThat(created).hasStatus(HttpStatus.CREATED);
    assertThat(created).bodyJson().extractingPath("$.start_time").isEqualTo("07:30");
    assertThat(created).bodyJson().extractingPath("$.shift").isEqualTo("MORNING");
    assertProblem(post("/v1/time-slots", body), HttpStatus.CONFLICT, "DUPLICATE_RESOURCE");
    String id = store.timeSlots().keySet().iterator().next().value();

    MvcTestResult inPlace = patch("/v1/time-slots/" + id, "\"1\"", "{\"end_time\":\"08:25\"}");
    assertThat(inPlace).hasStatus(HttpStatus.OK);
    assertThat(inPlace).bodyJson().extractingPath("$.id").isEqualTo(id);

    store.useInTimetable(new TimeSlotId(id));
    MvcTestResult version = patch("/v1/time-slots/" + id, "\"2\"", "{\"start_time\":\"07:35\"}");
    assertThat(version).hasStatus(HttpStatus.CREATED);
    assertThat(version).headers().containsHeader("Location");
    assertThat(version).bodyJson().extractingPath("$.version").isEqualTo(1);
    assertThat(version).bodyJson().extractingPath("$.start_time").isEqualTo("07:35");
    assertThat(store.timeSlots().get(new TimeSlotId(id)).active()).isFalse();
  }

  @Test
  void timeSlotFieldsHaveTheirOwnCodes() {
    MvcTestResult result =
        post(
            "/v1/time-slots",
            "{\"name\":\"x\",\"shift\":\"MORNING\",\"start_time\":\"09:00\",\"end_time\":\"08:00\",\"order\":1}");

    assertProblem(result, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
    assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("end_time");
    assertThat(result)
        .bodyJson()
        .extractingPath("$.errors[0].code")
        .isEqualTo("START_NOT_BEFORE_END");
  }

  @Test
  void aTermHasADeterministicIdAndDatesInItsYear() {
    MvcTestResult created =
        post(
            "/v1/academic-terms",
            "{\"year\":2026,\"semester\":1,\"start_date\":\"2026-02-23\",\"end_date\":\"2026-07-10\"}");
    MvcTestResult inverted =
        post(
            "/v1/academic-terms",
            "{\"year\":2026,\"semester\":2,\"start_date\":\"2026-12-01\",\"end_date\":\"2026-08-01\"}");
    MvcTestResult overlapping =
        post(
            "/v1/academic-terms",
            "{\"year\":2026,\"semester\":2,\"start_date\":\"2026-07-01\",\"end_date\":\"2026-12-01\"}");

    assertThat(created).hasStatus(HttpStatus.CREATED);
    assertThat(created).headers().hasValue("Location", "/v1/academic-terms/2026_1");
    assertThat(created).bodyJson().extractingPath("$.start_date").isEqualTo("2026-02-23");
    assertProblem(inverted, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
    assertThat(inverted)
        .bodyJson()
        .extractingPath("$.errors[0].code")
        .isEqualTo("TERM_DATES_INVALID");
    assertProblem(overlapping, HttpStatus.CONFLICT, "ACADEMIC_TERM_CONFLICT");
  }

  @Test
  void anEventAnswersWithTheReviewCountAndItsTypeNeverChanges() {
    MvcTestResult created =
        post(
            "/v1/calendar-events",
            "{\"type\":\"SCHOOL_SATURDAY\",\"start_date\":\"2026-10-24\",\"end_date\":\"2026-10-24\",\"description\":\"Reposição\",\"follows_weekday\":\"MONDAY\"}");

    assertThat(created).hasStatus(HttpStatus.CREATED);
    assertThat(created).bodyJson().extractingPath("$.review_flagged_count").isEqualTo(0);
    assertThat(created)
        .bodyJson()
        .extractingPath("$.calendar_event.follows_weekday")
        .isEqualTo("MONDAY");
    assertThat(created).bodyJson().extractingPath("$.calendar_event.version").isEqualTo(1);
    String location = created.getMvcResult().getResponse().getHeader("Location");
    MvcTestResult retyped = patch(location, "\"1\"", "{\"type\":\"HOLIDAY\"}");
    assertProblem(retyped, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
    assertThat(retyped).bodyJson().extractingPath("$.errors[0].code").isEqualTo("UNKNOWN_FIELD");
    MvcTestResult holiday =
        post(
            "/v1/calendar-events",
            "{\"type\":\"HOLIDAY\",\"start_date\":\"2026-10-24\",\"end_date\":\"2026-10-24\",\"description\":\"Feriado\"}");
    assertProblem(holiday, HttpStatus.CONFLICT, "ACADEMIC_TERM_CONFLICT");
  }

  @Test
  void anOverlappingLessonAnswersTheConflictsAndATeacherReadsTheOccurrences() {
    seedTimetable();
    String body =
        "{\"teacher_id\":\"ana\",\"subject_offering_id\":\"k1__s1\",\"time_slot_id\":\"t1\",\"weekday\":\"MONDAY\"}";
    MvcTestResult created = post("/v1/teaching-schedules", body);

    assertThat(created).hasStatus(HttpStatus.CREATED);
    assertThat(created).bodyJson().extractingPath("$.review_flagged_count").isEqualTo(0);
    assertThat(created)
        .bodyJson()
        .extractingPath("$.teaching_schedule.start_time")
        .isEqualTo("07:30");
    assertThat(created).bodyJson().extractingPath("$.teaching_schedule.valid_from").isNull();
    MvcTestResult conflict =
        post(
            "/v1/teaching-schedules",
            "{\"teacher_id\":\"bia\",\"subject_offering_id\":\"k1__s1\",\"time_slot_id\":\"t1\",\"weekday\":\"MONDAY\"}");
    assertProblem(conflict, HttpStatus.CONFLICT, "TEACHING_SCHEDULE_CONFLICT");
    assertThat(conflict).bodyJson().extractingPath("$.conflicts[0].side").isEqualTo("CLASS");
    assertThat(conflict).bodyJson().extractingPath("$.conflicts[0].teacher_name").isEqualTo("ana");
    assertThat(conflict).bodyJson().extractingPath("$.conflicts[0].class_name").isEqualTo("1º Ano");
    assertThat(conflict)
        .bodyJson()
        .extractingPath("$.conflicts[0].subject_name")
        .isEqualTo("Física");
    assertThat(conflict)
        .bodyJson()
        .extractingPath("$.conflicts[0].time_slot_name")
        .isEqualTo("1º período");
    assertThat(conflict).bodyJson().extractingPath("$.conflicts[0].start_time").isEqualTo("07:30");
    assertThat(conflict).bodyJson().extractingPath("$.conflicts[0].weekday").isEqualTo("MONDAY");
    assertThat(conflict).bodyJson().extractingPath("$.conflicts[0].valid_until").isNull();

    MvcTestResult week =
        mvc.get()
            .uri("/v1/teachers/ana/schedule-occurrences?date_from=2026-10-19&date_to=2026-10-25")
            .header("Authorization", TEACHER)
            .exchange();
    assertThat(week).hasStatus(HttpStatus.OK);
    assertThat(week).bodyJson().extractingPath("$.items[0].date").isEqualTo("2026-10-19");
    assertThat(week).bodyJson().extractingPath("$.items[0].course_name").isEqualTo("Course INF");
    assertThat(week)
        .bodyJson()
        .extractingPath("$.items[0].time_slots[0].time_slot_id")
        .isEqualTo("t1");
    assertThat(week)
        .bodyJson()
        .extractingPath("$.items[0].time_slots[0].shift")
        .isEqualTo("MORNING");
    assertThat(week).bodyJson().extractingPath("$.items[0].known_conflicts").asArray().isEmpty();
    MvcTestResult tooLong =
        mvc.get()
            .uri("/v1/teachers/ana/schedule-occurrences?date_from=2026-10-19&date_to=2026-12-25")
            .header("Authorization", TEACHER)
            .exchange();
    assertProblem(tooLong, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
  }

  @Test
  void aTeacherCannotChangeTheTimetable() {
    seedTimetable();

    MvcTestResult result =
        mvc.post()
            .uri("/v1/teaching-schedules")
            .header("Authorization", TEACHER)
            .contentType(MediaType.APPLICATION_JSON)
            .content(
                "{\"teacher_id\":\"ana\",\"subject_offering_id\":\"k1__s1\",\"time_slot_id\":\"t1\",\"weekday\":\"MONDAY\"}")
            .exchange();

    assertProblem(result, HttpStatus.FORBIDDEN, "FORBIDDEN");
  }

  private void seedTimetable() {
    store.add(course("c1", "INF"));
    SchoolClass schoolClass =
        store.add(
            SchoolClass.create(
                new ClassId("k1"), course("c1", "INF"), "1º Ano", 2026, null, null, NOW));
    Subject physics = store.add(Subject.create(new SubjectId("s1"), "Física", null, NOW));
    store.add(SubjectOffering.create(schoolClass, physics, null, NOW));
    store.add(
        TimeSlot.create(
            new TimeSlotId("t1"), "1º período", "MORNING", "07:30", "08:20", 1, null, NOW));
    store.add(new Teacher(new UserId("ana"), true));
    store.add(new Teacher(new UserId("bia"), true));
  }

  private MvcTestResult post(String uri, String json) {
    return mvc.post()
        .uri(uri)
        .header("Authorization", ADMIN)
        .contentType(MediaType.APPLICATION_JSON)
        .content(json)
        .exchange();
  }

  private MvcTestResult patch(String uri, String ifMatch, String json) {
    var request =
        mvc.patch().uri(uri).header("Authorization", ADMIN).contentType(MERGE_PATCH).content(json);
    if (ifMatch != null) {
      request = request.header("If-Match", ifMatch);
    }
    return request.exchange();
  }

  private static Course course(String id, String acronym) {
    return Course.create(new CourseId(id), "Course " + acronym, acronym, null, NOW);
  }

  private static void assertProblem(MvcTestResult result, HttpStatus status, String code) {
    assertThat(result).hasStatus(status).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
    assertThat(result).bodyJson().extractingPath("$.code").isEqualTo(code);
  }

  private static User user(String id, Role role) {
    return User.create(
        new UserId(id), id, email(id + "@school.example"), role, true, null, NOW.minusSeconds(60));
  }

  @TestConfiguration
  static class Fakes {

    private final Clock clock = Clock.fixed(NOW, ZoneId.of("UTC"));

    @Bean
    Clock clock() {
      return clock;
    }

    @Bean
    InMemoryIdentityStore identityStore() {
      return new InMemoryIdentityStore();
    }

    @Bean
    InMemoryAcademicStore academicStore() {
      return new InMemoryAcademicStore();
    }

    @Bean
    IdTokenVerifier idTokenVerifier() {
      return token -> {
        String[] parts = token.split("\\|", -1);
        if (parts.length != 3) {
          throw new DomainException(ProblemCode.UNAUTHENTICATED, "test: invalid token");
        }
        return new VerifiedIdentity(parts[0], parts[1], true, "google.com", parts[2], null);
      };
    }

    @Bean
    ResolveCurrentUser resolveCurrentUser(InMemoryIdentityStore store) {
      return new ResolveCurrentUser(store, Emails.POLICY);
    }

    @Bean
    ManageCourses manageCourses(InMemoryAcademicStore store) {
      return new ManageCourses(store, FixedSubstitutionReferences.NONE, clock);
    }

    @Bean
    ManageClasses manageClasses(InMemoryAcademicStore store) {
      return new ManageClasses(store, FixedSubstitutionReferences.NONE, clock);
    }

    @Bean
    ManageSubjects manageSubjects(InMemoryAcademicStore store) {
      return new ManageSubjects(store, FixedSubstitutionReferences.NONE, clock);
    }

    @Bean
    ManageSubjectOfferings manageSubjectOfferings(InMemoryAcademicStore store) {
      return new ManageSubjectOfferings(store, FixedSubstitutionReferences.NONE, clock);
    }

    @Bean
    ManageTimeSlots manageTimeSlots(InMemoryAcademicStore store) {
      return new ManageTimeSlots(store, FixedSubstitutionReferences.NONE, clock);
    }

    @Bean
    ManageAcademicTerms manageAcademicTerms(InMemoryAcademicStore store) {
      return new ManageAcademicTerms(store, clock);
    }

    @Bean
    ManageCalendarEvents manageCalendarEvents(InMemoryAcademicStore store) {
      return new ManageCalendarEvents(store, FixedSubstitutionReferences.NONE, clock);
    }

    @Bean
    ManageTeachingSchedules manageTeachingSchedules(InMemoryAcademicStore store) {
      return new ManageTeachingSchedules(store, FixedSubstitutionReferences.NONE, clock);
    }

    @Bean
    ListTeacherScheduleOccurrences listTeacherScheduleOccurrences(InMemoryAcademicStore store) {
      return new ListTeacherScheduleOccurrences(store, FixedSubstitutionReferences.NONE);
    }

    @Bean
    GetRecordDeactivationImpact impact(InMemoryAcademicStore store) {
      return new GetRecordDeactivationImpact(store, FixedSubstitutionReferences.NONE);
    }
  }
}
