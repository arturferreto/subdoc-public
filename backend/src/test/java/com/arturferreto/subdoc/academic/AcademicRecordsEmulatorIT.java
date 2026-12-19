package com.arturferreto.subdoc.academic;

import static com.arturferreto.subdoc.identity.domain.Emails.email;
import static org.assertj.core.api.Assertions.assertThat;

import com.arturferreto.subdoc.identity.application.port.IdentityStore;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.User;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.support.FirebaseEmulators;
import com.arturferreto.subdoc.support.FirebaseEmulators.Session;
import com.google.cloud.Timestamp;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class AcademicRecordsEmulatorIT {

  private final FirebaseEmulators emulators = new FirebaseEmulators();
  private final HttpClient http = HttpClient.newHttpClient();

  @LocalServerPort private int port;
  @Autowired private IdentityStore users;
  @Autowired private Firestore firestore;
  @Autowired private JsonMapper json;

  private String admin;
  private UserId adminId;

  @BeforeEach
  void signInAnAdmin() throws Exception {
    emulators.clearFirestore();
    adminId = seedAdmin();
    admin = signedIn(adminId);
  }

  @Test
  void theDocumentsHaveTheFieldsTheAppReads() throws Exception {
    String courseId = created("/v1/courses", "{\"name\":\"Informática\",\"acronym\":\"INF\"}");
    String classId =
        created(
            "/v1/classes",
            "{\"course_id\":\""
                + courseId
                + "\",\"name\":\"1º Ano\",\"year\":2026,\"semester\":null}");
    String subjectId = created("/v1/subjects", "{\"name\":\"Física\"}");

    DocumentSnapshot course = document("courses/" + courseId);
    assertThat(course.getString("name")).isEqualTo("Informática");
    assertThat(course.getString("acronym")).isEqualTo("INF");
    assertAudit(course);

    DocumentSnapshot schoolClass = document("classes/" + classId);
    assertThat(schoolClass.getString("course_id")).isEqualTo(courseId);
    assertThat(schoolClass.getString("course_name")).isEqualTo("Informática");
    assertThat(schoolClass.getLong("year")).isEqualTo(2026L);
    assertThat(schoolClass.contains("semester")).isTrue();
    assertThat(schoolClass.get("semester")).isNull();
    assertAudit(schoolClass);

    assertThat(document("subjects/" + subjectId).getString("name")).isEqualTo("Física");
    assertAudit(document("subjects/" + subjectId));
    assertThat(firestore.collection("unique_keys").get().get().size()).isEqualTo(3);
  }

  @Test
  void renamingACourseRewritesItsClasses() throws Exception {
    String courseId = created("/v1/courses", "{\"name\":\"Informática\",\"acronym\":\"INF\"}");
    String classId =
        created(
            "/v1/classes",
            "{\"course_id\":\"" + courseId + "\",\"name\":\"1º Ano\",\"year\":2026}");

    firestore.document("classes/" + classId).update("extra", "kept").get();

    HttpResponse<String> renamed =
        call("PATCH", "/v1/courses/" + courseId, "\"1\"", "{\"name\":\"Informática Integrado\"}");

    assertThat(renamed.statusCode()).as(renamed.body()).isEqualTo(200);
    DocumentSnapshot schoolClass = document("classes/" + classId);
    assertThat(schoolClass.getString("course_name")).isEqualTo("Informática Integrado");
    assertThat(schoolClass.getLong("version")).isEqualTo(1L);
    assertThat(schoolClass.getString("extra")).isEqualTo("kept");
  }

  @Test
  void aDuplicateIsRefusedAndARenameFreesTheOldKey() throws Exception {
    String subjectId = created("/v1/subjects", "{\"name\":\"Física\"}");

    HttpResponse<String> duplicate = call("POST", "/v1/subjects", null, "{\"name\":\" física \"}");
    assertThat(duplicate.statusCode()).isEqualTo(409);
    assertThat(json.readTree(duplicate.body()).get("code").asString())
        .isEqualTo("DUPLICATE_RESOURCE");

    HttpResponse<String> renamed =
        call("PATCH", "/v1/subjects/" + subjectId, "\"1\"", "{\"name\":\"Física I\"}");
    assertThat(renamed.statusCode()).as(renamed.body()).isEqualTo(200);
    assertThat(call("POST", "/v1/subjects", null, "{\"name\":\"Física\"}").statusCode())
        .isEqualTo(201);
    assertThat(firestore.collection("unique_keys").get().get().size()).isEqualTo(2);
  }

  @Test
  void twoAdminsCreatingTheSameCourseAtOnceCreateItOnce() throws Exception {
    String body = "{\"name\":\"Informática\",\"acronym\":\"INF\"}";
    CountDownLatch start = new CountDownLatch(1);
    List<Future<HttpResponse<String>>> results = new ArrayList<>();

    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
      for (int i = 0; i < 2; i++) {
        results.add(
            executor.submit(
                () -> {
                  start.await();
                  return call("POST", "/v1/courses", null, body);
                }));
      }
      start.countDown();
    }

    List<Integer> statuses = new ArrayList<>();
    for (Future<HttpResponse<String>> result : results) {
      statuses.add(result.get().statusCode());
    }
    assertThat(statuses).containsExactlyInAnyOrder(201, 409);
    assertThat(firestore.collection("courses").get().get().size()).isEqualTo(1);
  }

  @Test
  void aStaleVersionIsRefusedAndTheImpactIsZero() throws Exception {
    String courseId = created("/v1/courses", "{\"name\":\"Informática\",\"acronym\":\"INF\"}");
    assertThat(
            call("PATCH", "/v1/courses/" + courseId, "\"1\"", "{\"is_active\":false}").statusCode())
        .isEqualTo(200);

    HttpResponse<String> stale =
        call("PATCH", "/v1/courses/" + courseId, "\"1\"", "{\"is_active\":true}");
    HttpResponse<String> impact =
        call("GET", "/v1/courses/" + courseId + "/deactivation-impact", null, null);

    assertThat(stale.statusCode()).isEqualTo(412);
    assertThat(impact.statusCode()).isEqualTo(200);
    assertThat(json.readTree(impact.body()).get("future_substitutions_count").asInt()).isZero();
    assertThat(document("courses/" + courseId).getBoolean("is_active")).isFalse();
  }

  @Test
  void anOfferingHasTheFieldsTheAppReads() throws Exception {
    String classId =
        classOf(created("/v1/courses", "{\"name\":\"Informática\",\"acronym\":\"INF\"}"));
    String subjectId = created("/v1/subjects", "{\"name\":\"Física\"}");

    String offeringId =
        created(
            "/v1/subject-offerings",
            "{\"class_id\":\"" + classId + "\",\"subject_id\":\"" + subjectId + "\"}");

    assertThat(offeringId).isEqualTo(classId + "__" + subjectId);
    DocumentSnapshot offering = document("subject_offerings/" + offeringId);
    assertThat(offering.getString("class_id")).isEqualTo(classId);
    assertThat(offering.getString("subject_id")).isEqualTo(subjectId);
    assertThat(offering.getString("course_id")).isNotBlank();
    assertThat(offering.getString("class_name")).isEqualTo("1º Ano");
    assertThat(offering.getString("subject_name")).isEqualTo("Física");
    assertAudit(offering);
  }

  @Test
  void renamingTheSubjectRewritesItsOfferings() throws Exception {
    String classId =
        classOf(created("/v1/courses", "{\"name\":\"Informática\",\"acronym\":\"INF\"}"));
    String subjectId = created("/v1/subjects", "{\"name\":\"Física\"}");
    String offeringId =
        created(
            "/v1/subject-offerings",
            "{\"class_id\":\"" + classId + "\",\"subject_id\":\"" + subjectId + "\"}");

    HttpResponse<String> renamed =
        call("PATCH", "/v1/subjects/" + subjectId, "\"1\"", "{\"name\":\"Física I\"}");

    assertThat(renamed.statusCode()).as(renamed.body()).isEqualTo(200);
    DocumentSnapshot offering = document("subject_offerings/" + offeringId);
    assertThat(offering.getString("subject_name")).isEqualTo("Física I");
    assertThat(offering.getLong("version")).isEqualTo(1L);
  }

  @Test
  void twoAdminsOfferingTheSameSubjectAtOnceOfferItOnce() throws Exception {
    String classId =
        classOf(created("/v1/courses", "{\"name\":\"Informática\",\"acronym\":\"INF\"}"));
    String subjectId = created("/v1/subjects", "{\"name\":\"Física\"}");
    String body = "{\"class_id\":\"" + classId + "\",\"subject_id\":\"" + subjectId + "\"}";
    CountDownLatch start = new CountDownLatch(1);
    List<Future<HttpResponse<String>>> results = new ArrayList<>();

    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
      for (int i = 0; i < 2; i++) {
        results.add(
            executor.submit(
                () -> {
                  start.await();
                  return call("POST", "/v1/subject-offerings", null, body);
                }));
      }
      start.countDown();
    }

    List<Integer> statuses = new ArrayList<>();
    for (Future<HttpResponse<String>> result : results) {
      statuses.add(result.get().statusCode());
    }
    assertThat(statuses).containsExactlyInAnyOrder(201, 409);
    assertThat(document("subject_offerings/" + classId + "__" + subjectId).getLong("version"))
        .isEqualTo(1L);
  }

  @Test
  void timeSlotsTermsAndEventsStoreDatesAndTimesAsText() throws Exception {
    String slotId =
        created(
            "/v1/time-slots",
            "{\"name\":\"1º período\",\"shift\":\"MORNING\",\"start_time\":\"07:30\",\"end_time\":\"08:20\",\"order\":1}");
    created(
        "/v1/academic-terms",
        "{\"year\":2026,\"semester\":2,\"start_date\":\"2026-07-27\",\"end_date\":\"2026-12-18\"}");
    HttpResponse<String> event =
        call(
            "POST",
            "/v1/calendar-events",
            null,
            "{\"type\":\"SCHOOL_SATURDAY\",\"start_date\":\"2026-10-24\",\"end_date\":\"2026-10-24\",\"description\":\"Reposição\",\"follows_weekday\":\"MONDAY\"}");
    assertThat(event.statusCode()).as(event.body()).isEqualTo(201);
    String eventId = json.readTree(event.body()).get("calendar_event").get("id").asString();

    DocumentSnapshot slot = document("time_slots/" + slotId);
    assertThat(slot.getString("shift")).isEqualTo("MORNING");
    assertThat(slot.getString("start_time")).isEqualTo("07:30");
    assertThat(slot.getString("end_time")).isEqualTo("08:20");
    assertThat(slot.getLong("order")).isEqualTo(1L);
    assertAudit(slot);
    DocumentSnapshot term = document("academic_terms/2026_2");
    assertThat(term.getLong("year")).isEqualTo(2026L);
    assertThat(term.getLong("semester")).isEqualTo(2L);
    assertThat(term.getString("start_date")).isEqualTo("2026-07-27");
    assertThat(term.getString("end_date")).isEqualTo("2026-12-18");
    assertAudit(term);
    DocumentSnapshot saturday = document("calendar_events/" + eventId);
    assertThat(saturday.getString("type")).isEqualTo("SCHOOL_SATURDAY");
    assertThat(saturday.getString("start_date")).isEqualTo("2026-10-24");
    assertThat(saturday.getString("follows_weekday")).isEqualTo("MONDAY");
    assertThat(saturday.getString("description")).isEqualTo("Reposição");
    assertAudit(saturday);
  }

  @Test
  void newTimesOnATimeSlotOfTheTimetableMakeANewVersion() throws Exception {
    String slotId =
        created(
            "/v1/time-slots",
            "{\"name\":\"1º período\",\"shift\":\"MORNING\",\"start_time\":\"07:30\",\"end_time\":\"08:20\",\"order\":1}");
    firestore.document("time_slots/" + slotId).update("in_timetable", true).get();

    HttpResponse<String> edited =
        call("PATCH", "/v1/time-slots/" + slotId, "\"1\"", "{\"start_time\":\"07:40\"}");

    assertThat(edited.statusCode()).as(edited.body()).isEqualTo(201);
    String versionId = json.readTree(edited.body()).get("id").asString();
    assertThat(versionId).isNotEqualTo(slotId);
    assertThat(document("time_slots/" + slotId).getBoolean("is_active")).isFalse();
    assertThat(document("time_slots/" + slotId).getString("start_time")).isEqualTo("07:30");
    assertThat(document("time_slots/" + versionId).getString("start_time")).isEqualTo("07:40");
    assertThat(firestore.collection("unique_keys").get().get().size()).isEqualTo(2);
  }

  @Test
  void twoAdminsRegisteringOverlappingTermsAtOnceCommitOnlyOne() throws Exception {
    List<String> bodies =
        List.of(
            "{\"year\":2026,\"semester\":1,\"start_date\":\"2026-02-23\",\"end_date\":\"2026-08-10\"}",
            "{\"year\":2026,\"semester\":2,\"start_date\":\"2026-07-27\",\"end_date\":\"2026-12-18\"}");
    CountDownLatch start = new CountDownLatch(1);
    List<Future<HttpResponse<String>>> results = new ArrayList<>();

    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
      for (String body : bodies) {
        results.add(
            executor.submit(
                () -> {
                  start.await();
                  return call("POST", "/v1/academic-terms", null, body);
                }));
      }
      start.countDown();
    }

    List<Integer> statuses = new ArrayList<>();
    for (Future<HttpResponse<String>> result : results) {
      statuses.add(result.get().statusCode());
    }
    assertThat(statuses).containsExactlyInAnyOrder(201, 409);
    assertThat(firestore.collection("academic_terms").get().get().size()).isEqualTo(1);
  }

  @Test
  void aLessonKeepsItsLocksAndMakesItsAdminTeacherEligible() throws Exception {
    Timetable t = timetable();
    assertThat(document("teacher_directory/" + adminId.value()).getBoolean("can_substitute"))
        .isFalse();

    String lessonId = lesson(t.offeringId(), t.slotId(), "MONDAY");

    DocumentSnapshot lesson = document("teaching_schedules/" + lessonId);
    assertThat(lesson.getString("teacher_id")).isEqualTo(adminId.value());
    assertThat(lesson.getString("weekday")).isEqualTo("MONDAY");
    assertThat(lesson.getString("class_id")).isEqualTo(t.classId());
    assertThat(lesson.getString("start_time")).isEqualTo("07:30");
    assertThat(lesson.contains("valid_from")).isTrue();
    assertThat(lesson.get("valid_from")).isNull();
    assertAudit(lesson);
    assertThat(document("grid_locks/teacher_" + adminId.value() + "_MONDAY").get("entries"))
        .asList()
        .hasSize(1);
    assertThat(document("grid_locks/class_" + t.classId() + "_MONDAY").get("entries"))
        .asList()
        .hasSize(1);
    assertThat(document("users/" + adminId.value()).getLong("active_schedule_count")).isEqualTo(1L);
    assertThat(document("time_slots/" + t.slotId()).getBoolean("in_timetable")).isTrue();
    assertThat(document("time_slots/" + t.slotId()).getLong("version")).isEqualTo(1L);
    DocumentSnapshot directory = document("teacher_directory/" + adminId.value());
    assertThat(directory.getBoolean("has_schedule")).isTrue();
    assertThat(directory.getBoolean("can_substitute")).isTrue();
    assertThat(directory.getString("email")).isEqualTo(adminId.value() + "@school.example");

    HttpResponse<String> off =
        call("PATCH", "/v1/teaching-schedules/" + lessonId, "\"1\"", "{\"is_active\":false}");
    assertThat(off.statusCode()).as(off.body()).isEqualTo(200);
    assertThat(document("teacher_directory/" + adminId.value()).getBoolean("can_substitute"))
        .isFalse();
    assertThat(document("users/" + adminId.value()).getLong("version")).isEqualTo(1L);
  }

  @Test
  void twoAdminsSavingOverlappingLessonsAtOnceCommitOnlyOne() throws Exception {
    Timetable t = timetable();
    String otherSlot =
        created(
            "/v1/time-slots",
            "{\"name\":\"Aula dupla\",\"shift\":\"MORNING\",\"start_time\":\"07:00\",\"end_time\":\"08:00\",\"order\":9}");
    List<String> bodies =
        List.of(
            lessonBody(t.offeringId(), t.slotId(), "MONDAY"),
            lessonBody(t.offeringId(), otherSlot, "MONDAY"));
    CountDownLatch start = new CountDownLatch(1);
    List<Future<HttpResponse<String>>> results = new ArrayList<>();

    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
      for (String body : bodies) {
        results.add(
            executor.submit(
                () -> {
                  start.await();
                  return call("POST", "/v1/teaching-schedules", null, body);
                }));
      }
      start.countDown();
    }

    List<Integer> statuses = new ArrayList<>();
    String conflict = null;
    for (Future<HttpResponse<String>> result : results) {
      statuses.add(result.get().statusCode());
      if (result.get().statusCode() == 409) {
        conflict = result.get().body();
      }
    }
    assertThat(statuses).containsExactlyInAnyOrder(201, 409);
    JsonNode problem = json.readTree(conflict);
    assertThat(problem.get("code").asString()).isEqualTo("TEACHING_SCHEDULE_CONFLICT");
    assertThat(problem.get("conflicts").get(0).get("side").asString()).isEqualTo("TEACHER");
    assertThat(firestore.collection("teaching_schedules").get().get().size()).isEqualTo(1);
    assertThat(document("users/" + adminId.value()).getLong("active_schedule_count")).isEqualTo(1L);
  }

  @Test
  void aTimeSlotUsedByALessonGetsANewVersionWhenItsTimesChange() throws Exception {
    Timetable t = timetable();
    lesson(t.offeringId(), t.slotId(), "MONDAY");

    HttpResponse<String> edited =
        call("PATCH", "/v1/time-slots/" + t.slotId(), "\"1\"", "{\"start_time\":\"07:40\"}");

    assertThat(edited.statusCode()).as(edited.body()).isEqualTo(201);
    assertThat(document("time_slots/" + t.slotId()).getBoolean("is_active")).isFalse();
    assertThat(document("time_slots/" + t.slotId()).getString("start_time")).isEqualTo("07:30");
  }

  @Test
  void theOccurrencesFollowTheCalendar() throws Exception {
    Timetable t = timetable();
    lesson(t.offeringId(), t.slotId(), "MONDAY");
    HttpResponse<String> holiday =
        call(
            "POST",
            "/v1/calendar-events",
            null,
            "{\"type\":\"HOLIDAY\",\"start_date\":\"2026-10-26\",\"end_date\":\"2026-10-26\",\"description\":\"Feriado\"}");
    assertThat(holiday.statusCode()).as(holiday.body()).isEqualTo(201);

    HttpResponse<String> week =
        call(
            "GET",
            "/v1/teachers/"
                + adminId.value()
                + "/schedule-occurrences?date_from=2026-10-19&date_to=2026-10-26",
            null,
            null);

    assertThat(week.statusCode()).as(week.body()).isEqualTo(200);
    JsonNode items = json.readTree(week.body()).get("items");
    assertThat(items).hasSize(1);
    assertThat(items.get(0).get("date").asString()).isEqualTo("2026-10-19");
    assertThat(items.get(0).get("subject_name").asString()).isEqualTo("Física");
    assertThat(items.get(0).get("course_name").asString()).isEqualTo("Informática");
    assertThat(items.get(0).get("time_slots").get(0).get("name").asString())
        .isEqualTo("1º período");
  }

  private record Timetable(String classId, String offeringId, String slotId) {}

  private Timetable timetable() throws Exception {
    String classId =
        classOf(created("/v1/courses", "{\"name\":\"Informática\",\"acronym\":\"INF\"}"));
    String subjectId = created("/v1/subjects", "{\"name\":\"Física\"}");
    String offeringId =
        created(
            "/v1/subject-offerings",
            "{\"class_id\":\"" + classId + "\",\"subject_id\":\"" + subjectId + "\"}");
    String slotId =
        created(
            "/v1/time-slots",
            "{\"name\":\"1º período\",\"shift\":\"MORNING\",\"start_time\":\"07:30\",\"end_time\":\"08:20\",\"order\":1}");
    return new Timetable(classId, offeringId, slotId);
  }

  private String lessonBody(String offeringId, String slotId, String weekday) {
    return "{\"teacher_id\":\""
        + adminId.value()
        + "\",\"subject_offering_id\":\""
        + offeringId
        + "\",\"time_slot_id\":\""
        + slotId
        + "\",\"weekday\":\""
        + weekday
        + "\"}";
  }

  private String lesson(String offeringId, String slotId, String weekday) throws Exception {
    HttpResponse<String> response =
        call("POST", "/v1/teaching-schedules", null, lessonBody(offeringId, slotId, weekday));
    assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
    return json.readTree(response.body()).get("teaching_schedule").get("id").asString();
  }

  private String classOf(String courseId) throws Exception {
    return created(
        "/v1/classes", "{\"course_id\":\"" + courseId + "\",\"name\":\"1º Ano\",\"year\":2026}");
  }

  private void assertAudit(DocumentSnapshot doc) {
    assertThat(doc.getBoolean("is_active")).isTrue();
    assertThat(doc.getLong("version")).isEqualTo(1L);
    assertThat(doc.get("created_at")).isInstanceOf(Timestamp.class);
    assertThat(doc.get("updated_at")).isInstanceOf(Timestamp.class);
    assertThat(doc.getString("created_by_id")).isNotBlank();
  }

  private DocumentSnapshot document(String path) throws Exception {
    DocumentSnapshot doc = firestore.document(path).get().get();
    assertThat(doc.exists()).as(path).isTrue();
    return doc;
  }

  private String created(String path, String body) throws Exception {
    HttpResponse<String> response = call("POST", path, null, body);
    assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
    return json.readTree(response.body()).get("id").asString();
  }

  private UserId seedAdmin() {
    String id = "adm-" + UUID.randomUUID().toString().substring(0, 8);
    UserId userId = new UserId(id);
    Instant now = Instant.now();
    users.inTransaction(
        tx -> {
          tx.saveUser(
              User.create(userId, id, email(id + "@school.example"), Role.ADMIN, true, null, now));
          tx.createAuthorization(id + "@school.example", userId, now);
          tx.saveActiveAdminCount(1);
          return null;
        });
    return userId;
  }

  private String signedIn(UserId id) throws Exception {
    Session session = emulators.signInWithGoogle(id.value() + "@school.example");
    HttpResponse<String> login =
        http.send(
            HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/v1/session"))
                .header("Authorization", "Bearer " + session.idToken())
                .POST(HttpRequest.BodyPublishers.noBody())
                .build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(login.statusCode()).as(login.body()).isEqualTo(200);
    return emulators.refresh(session);
  }

  private HttpResponse<String> call(String method, String path, String ifMatch, String body)
      throws Exception {
    HttpRequest.Builder request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
            .header("Authorization", "Bearer " + admin)
            .method(
                method,
                body == null
                    ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(body));
    if (body != null) {
      request.header(
          "Content-Type",
          method.equals("PATCH") ? "application/merge-patch+json" : "application/json");
    }
    if (ifMatch != null) {
      request.header("If-Match", ifMatch);
    }
    return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
  }
}
