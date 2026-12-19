package com.arturferreto.subdoc.substitution;

import static com.arturferreto.subdoc.identity.domain.Emails.email;
import static com.arturferreto.subdoc.platform.firebase.FirestoreCalls.instant;
import static org.assertj.core.api.Assertions.assertThat;

import com.arturferreto.subdoc.academic.application.port.SubstitutionReferences;
import com.arturferreto.subdoc.academic.domain.RecordKind;
import com.arturferreto.subdoc.identity.application.port.IdentityStore;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.User;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.maintenance.adapter.firestore.MaintenanceTaskDocuments;
import com.arturferreto.subdoc.maintenance.domain.MaintenanceTask;
import com.arturferreto.subdoc.maintenance.domain.Selector;
import com.arturferreto.subdoc.notification.adapter.firestore.NotificationDocuments;
import com.arturferreto.subdoc.notification.domain.Notification;
import com.arturferreto.subdoc.notification.domain.NotificationType;
import com.arturferreto.subdoc.platform.security.SchedulerTokenVerifier;
import com.arturferreto.subdoc.substitution.application.SendDailyReminders;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import com.arturferreto.subdoc.support.FirebaseEmulators;
import com.arturferreto.subdoc.support.FirebaseEmulators.Session;
import com.arturferreto.subdoc.support.SchedulerTokens;
import com.google.cloud.Timestamp;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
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
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(
    webEnvironment = WebEnvironment.RANDOM_PORT,
    properties = "app.volunteer-broadcast.enabled=true")
class SubstitutionsEmulatorIT {

  @TestConfiguration
  static class SchedulerKeys {

    @Bean
    @Primary
    SchedulerTokenVerifier testSchedulerTokenVerifier() {
      return SchedulerTokens.verifier(SchedulerTokens.INVOKER);
    }
  }

  private final FirebaseEmulators emulators = new FirebaseEmulators();
  private final HttpClient http = HttpClient.newHttpClient();

  @LocalServerPort private int port;
  @Autowired private IdentityStore users;
  @Autowired private Firestore firestore;
  @Autowired private JsonMapper json;
  @Autowired private SubstitutionReferences references;
  @Autowired private SendDailyReminders reminders;
  @Autowired private SubstitutionStore store;

  private String admin;
  private UserId adminId;
  private UserId teacherId;
  private String teacher;
  private String otherTeacher;
  private UserId otherTeacherId;
  private String courseId;
  private String offeringId;
  private String slotId;
  private String classId;

  private final LocalDate date = nextWeekday(LocalDate.now(ZoneId.of("America/Sao_Paulo")));

  @BeforeEach
  void seed() throws Exception {
    emulators.clearFirestore();
    adminId = seedUser(Role.ADMIN, "adm");
    admin = signedIn(adminId);
    teacherId = seedUser(Role.TEACHER, "tea");
    teacher = signedIn(teacherId);
    otherTeacherId = seedUser(Role.TEACHER, "oth");
    otherTeacher = signedIn(otherTeacherId);
    courseId = created("/v1/courses", "{\"name\":\"Informática\",\"acronym\":\"INF\"}");
    classId =
        created(
            "/v1/classes",
            "{\"course_id\":\"" + courseId + "\",\"name\":\"1º Ano\",\"year\":2026}");
    String subjectId = created("/v1/subjects", "{\"name\":\"Física\"}");
    offeringId =
        created(
            "/v1/subject-offerings",
            "{\"class_id\":\"" + classId + "\",\"subject_id\":\"" + subjectId + "\"}");
    slotId =
        created(
            "/v1/time-slots",
            "{\"name\":\"1º período\",\"shift\":\"MORNING\",\"start_time\":\"07:30\",\"end_time\":\"08:20\",\"order\":1}");
    HttpResponse<String> lesson =
        call(
            admin,
            "POST",
            "/v1/teaching-schedules",
            null,
            "{\"teacher_id\":\""
                + teacherId.value()
                + "\",\"subject_offering_id\":\""
                + offeringId
                + "\",\"time_slot_id\":\""
                + slotId
                + "\",\"weekday\":\""
                + date.getDayOfWeek()
                + "\"}");
    assertThat(lesson.statusCode()).as(lesson.body()).isEqualTo(201);
  }

  @Test
  void aBodyWithoutALengthOverOneMegabyteIsA400OnBody() throws Exception {
    byte[] body =
        ("{\"name\":\"" + "x".repeat(1024 * 1024) + "\"}").getBytes(StandardCharsets.UTF_8);

    HttpResponse<String> response =
        http.send(
            HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/v1/subjects"))
                .header("Authorization", "Bearer " + admin)
                .header("Content-Type", "application/json")
                .POST(
                    HttpRequest.BodyPublishers.ofInputStream(() -> new ByteArrayInputStream(body)))
                .build(),
            HttpResponse.BodyHandlers.ofString());

    assertThat(response.statusCode()).as(response.body()).isEqualTo(400);
    JsonNode error = json.readTree(response.body()).get("errors").get(0);
    assertThat(error.get("field").asString()).isEqualTo("body");
    assertThat(error.get("code").asString()).isEqualTo("MAX_LENGTH");
  }

  @Test
  void aTeacherCreatesAndTheDocumentsHaveWhatTheAppReads() throws Exception {
    HttpResponse<String> response = create(teacher, null);

    assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
    assertThat(response.headers().firstValue("ETag")).contains("\"1\"");
    JsonNode body = json.readTree(response.body());
    String id = body.get("id").asString();
    assertThat(response.headers().firstValue("Location")).contains("/v1/substitutions/" + id);
    assertThat(body.get("status").asString()).isEqualTo("PENDING_SUBSTITUTE");
    assertThat(body.get("justification").asString()).isEqualTo("Consulta médica");
    assertThat(body.get("justification_visible").asBoolean()).isTrue();

    DocumentSnapshot doc = firestore.document("substitutions/" + id).get().get();
    assertThat(doc.contains("justification")).isFalse();
    assertThat(doc.getString("requester_id")).isEqualTo(teacherId.value());
    assertThat(doc.getString("substitution_date")).isEqualTo(date.toString());
    assertThat(doc.get("week_starts")).isEqualTo(List.of(date.with(DayOfWeek.MONDAY).toString()));
    assertThat(doc.get("participant_ids")).isEqualTo(List.of(teacherId.value()));
    assertThat(doc.get("time_slot_ids")).isEqualTo(List.of(slotId));
    assertThat(doc.getTimestamp("completes_at")).isNotNull();
    assertThat(doc.getLong("version")).isEqualTo(1L);

    DocumentSnapshot details =
        firestore.document("substitutions/" + id + "/private/details").get().get();
    assertThat(details.getString("justification")).isEqualTo("Consulta médica");
    assertThat(details.get("reader_ids")).isEqualTo(List.of(teacherId.value()));
    assertThat(firestore.collection("substitutions/" + id + "/events").get().get().size())
        .isEqualTo(1);
    assertThat(
            firestore
                .document("schedule_locks/teacher_" + teacherId.value() + "_" + date)
                .get()
                .get()
                .get("entries"))
        .asList()
        .hasSize(1);
    assertThat(
            firestore.document("schedule_locks/class_" + classId + "_" + date).get().get().exists())
        .isTrue();
    assertThat(references.anySubstitutionUses(RecordKind.TIME_SLOT, slotId)).isTrue();
  }

  @Test
  void anotherTeacherReadsTheDetailWithoutTheJustification() throws Exception {
    String id = json.readTree(create(teacher, null).body()).get("id").asString();

    HttpResponse<String> asOther = call(otherTeacher, "GET", "/v1/substitutions/" + id, null, null);
    HttpResponse<String> asAdmin = call(admin, "GET", "/v1/substitutions/" + id, null, null);

    assertThat(asOther.statusCode()).isEqualTo(200);
    assertThat(json.readTree(asOther.body()).get("justification").isNull()).isTrue();
    assertThat(json.readTree(asOther.body()).get("justification_visible").asBoolean()).isFalse();
    assertThat(json.readTree(asAdmin.body()).get("justification").asString())
        .isEqualTo("Consulta médica");
    assertThat(call(admin, "GET", "/v1/substitutions/missing", null, null).statusCode())
        .isEqualTo(404);
  }

  @Test
  void theSameKeyReturnsTheSameSubstitution() throws Exception {
    String key = UUID.randomUUID().toString();

    HttpResponse<String> first = create(teacher, key);
    HttpResponse<String> retry = create(teacher, key);

    assertThat(retry.statusCode()).as(retry.body()).isEqualTo(201);
    assertThat(json.readTree(retry.body()).get("id"))
        .isEqualTo(json.readTree(first.body()).get("id"));
    assertThat(firestore.collection("substitutions").get().get().size()).isEqualTo(1);
  }

  @Test
  void twoRequestsForTheSameLessonAtOnceCreateOneAndTheOtherConflicts() throws Exception {
    CountDownLatch start = new CountDownLatch(1);
    List<Future<HttpResponse<String>>> results = new ArrayList<>();
    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
      for (int i = 0; i < 2; i++) {
        results.add(
            executor.submit(
                () -> {
                  start.await();
                  return create(teacher, null);
                }));
      }
      start.countDown();
    }
    List<Integer> statuses = new ArrayList<>();
    String conflictCode = null;
    for (Future<HttpResponse<String>> result : results) {
      HttpResponse<String> response = result.get();
      statuses.add(response.statusCode());
      if (response.statusCode() == 409) {
        JsonNode problem = json.readTree(response.body());
        assertThat(problem.get("code").asString()).isEqualTo("SCHEDULE_CONFLICT");
        conflictCode = problem.get("conflicts").get(0).get("code").asString();
      }
    }

    assertThat(statuses).containsExactlyInAnyOrder(201, 409);
    assertThat(conflictCode).isEqualTo("DUPLICATE_SUBSTITUTION");
    assertThat(firestore.collection("substitutions").get().get().size()).isEqualTo(1);
  }

  @Test
  void theRequesterCancelsAndReopensWithIfMatch() throws Exception {
    String id = json.readTree(create(teacher, null).body()).get("id").asString();
    String path = "/v1/substitutions/" + id;
    String teacherLock = "schedule_locks/teacher_" + teacherId.value() + "_" + date;

    assertThat(
            command(teacher, path + "/cancel", null, "{\"cancellation_reason\":\"x\"}")
                .statusCode())
        .isEqualTo(428);
    assertThat(
            command(teacher, path + "/cancel", "\"9\"", "{\"cancellation_reason\":\"x\"}")
                .statusCode())
        .isEqualTo(412);
    HttpResponse<String> cancelled =
        command(teacher, path + "/cancel", "\"1\"", "{\"cancellation_reason\":\" Viagem \"}");

    assertThat(cancelled.statusCode()).as(cancelled.body()).isEqualTo(200);
    assertThat(cancelled.headers().firstValue("ETag")).contains("\"2\"");
    JsonNode result = json.readTree(cancelled.body());
    assertThat(result.get("requires_reconfirmation").asBoolean()).isFalse();
    assertThat(result.get("substitution").get("status").asString()).isEqualTo("CANCELLED");
    assertThat(result.get("substitution").get("cancellation_reason").asString())
        .isEqualTo("Viagem");
    DocumentSnapshot doc = firestore.document("substitutions/" + id).get().get();
    assertThat(doc.getString("cancelled_by_id")).isEqualTo(teacherId.value());
    assertThat(doc.getTimestamp("cancelled_at")).isNotNull();
    assertThat(firestore.document(teacherLock).get().get().get("entries")).asList().isEmpty();

    HttpResponse<String> reopened = command(teacher, path + "/reopen", "\"2\"", null);

    assertThat(reopened.statusCode()).as(reopened.body()).isEqualTo(200);
    JsonNode substitution = json.readTree(reopened.body()).get("substitution");
    assertThat(substitution.get("status").asString()).isEqualTo("PENDING_SUBSTITUTE");
    assertThat(substitution.get("cancellation_reason").isNull()).isTrue();
    assertThat(substitution.get("reopened_by_id").asString()).isEqualTo(teacherId.value());
    assertThat(json.readTree(reopened.body()).get("substitute_dropped").asBoolean()).isFalse();
    assertThat(firestore.document(teacherLock).get().get().get("entries")).asList().hasSize(1);
    assertThat(firestore.collection("substitutions/" + id + "/events").get().get().size())
        .isEqualTo(3);
    assertThat(
            command(otherTeacher, path + "/cancel", "\"3\"", "{\"cancellation_reason\":\"x\"}")
                .statusCode())
        .isEqualTo(403);
  }

  @Test
  void theRequesterEditsButNeverTheRequesterField() throws Exception {
    String id = json.readTree(create(teacher, null).body()).get("id").asString();
    String path = "/v1/substitutions/" + id;

    HttpResponse<String> requester =
        patch(teacher, path, "\"1\"", "{\"requester_id\":\"" + teacherId.value() + "\"}");
    assertThat(requester.statusCode()).isEqualTo(400);
    assertThat(json.readTree(requester.body()).get("errors").get(0).get("code").asString())
        .isEqualTo("UNKNOWN_FIELD");

    HttpResponse<String> edited =
        patch(
            teacher,
            path,
            "\"1\"",
            "{\"justification\":\"Exame\",\"has_activity_declaration\":true}");
    assertThat(edited.statusCode()).as(edited.body()).isEqualTo(200);
    assertThat(edited.headers().firstValue("ETag")).contains("\"2\"");
    assertThat(json.readTree(edited.body()).get("requires_reconfirmation").asBoolean()).isFalse();
    assertThat(
            firestore
                .document("substitutions/" + id + "/private/details")
                .get()
                .get()
                .getString("justification"))
        .isEqualTo("Exame");

    HttpRequest put =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + path + "/justification"))
            .header("Authorization", "Bearer " + teacher)
            .header("Content-Type", "application/json")
            .header("If-Match", "\"2\"")
            .PUT(
                HttpRequest.BodyPublishers.ofString(
                    "{\"justification\":\"Exame de rotina\",\"has_activity_declaration\":true}"))
            .build();
    HttpResponse<String> justification = http.send(put, HttpResponse.BodyHandlers.ofString());
    assertThat(justification.statusCode()).as(justification.body()).isEqualTo(200);
    assertThat(
            json.readTree(justification.body()).get("substitution").get("justification").asString())
        .isEqualTo("Exame de rotina");
    assertThat(
            patch(otherTeacher, path, "\"3\"", "{\"has_activity_declaration\":true}").statusCode())
        .isEqualTo(403);
  }

  private HttpResponse<String> patch(String token, String path, String ifMatch, String body)
      throws Exception {
    return http.send(
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
            .header("Authorization", "Bearer " + token)
            .header("Content-Type", "application/merge-patch+json")
            .header("If-Match", ifMatch)
            .method("PATCH", HttpRequest.BodyPublishers.ofString(body))
            .build(),
        HttpResponse.BodyHandlers.ofString());
  }

  private HttpResponse<String> command(String token, String path, String ifMatch, String body)
      throws Exception {
    HttpRequest.Builder request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
            .header("Authorization", "Bearer " + token)
            .POST(
                body == null
                    ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(body));
    if (body != null) {
      request.header("Content-Type", "application/json");
    }
    if (ifMatch != null) {
      request.header("If-Match", ifMatch);
    }
    return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
  }

  @Test
  void candidatesAndValidateAnswerWithoutWriting() throws Exception {
    String body =
        "{\"mode\":\"SUBSTITUTE\",\"subject_offering_id\":\""
            + offeringId
            + "\",\"date\":\""
            + date
            + "\",\"time_slot_ids\":[\""
            + slotId
            + "\"]}";

    HttpResponse<String> found = call(teacher, "POST", "/v1/substitutions/candidates", null, body);

    assertThat(found.statusCode()).as(found.body()).isEqualTo(200);
    JsonNode items = json.readTree(found.body()).get("items");
    assertThat(items.size()).isEqualTo(1);
    assertThat(items.get(0).get("available").asBoolean()).isTrue();
    assertThat(items.get(0).get("conflict").isNull()).isTrue();

    assertThat(create(teacher, null).statusCode()).isEqualTo(201);
    HttpResponse<String> duplicate =
        call(
            teacher,
            "POST",
            "/v1/substitutions/validate",
            null,
            "{\"subject_offering_id\":\""
                + offeringId
                + "\",\"substitution_date\":\""
                + date
                + "\",\"time_slot_ids\":[\""
                + slotId
                + "\"]}");
    assertThat(duplicate.statusCode()).as(duplicate.body()).isEqualTo(200);
    JsonNode result = json.readTree(duplicate.body());
    assertThat(result.get("valid").asBoolean()).isFalse();
    assertThat(result.get("conflicts").get(0).get("code").asString())
        .isEqualTo("DUPLICATE_SUBSTITUTION");
    assertThat(result.get("conflicts").get(0).get("teacher_name").asString()).isNotBlank();
    assertThat(firestore.collection("substitutions").get().get().size()).isEqualTo(1);
  }

  @Test
  void twoRequestersDesignatingTheSameSubstituteAtOnceGetOneSuccessAndOneConflict()
      throws Exception {
    String otherClass =
        created(
            "/v1/classes",
            "{\"course_id\":\"" + courseId + "\",\"name\":\"2º Ano\",\"year\":2026}");
    String otherSubject = created("/v1/subjects", "{\"name\":\"Química\"}");
    String otherOffering =
        created(
            "/v1/subject-offerings",
            "{\"class_id\":\"" + otherClass + "\",\"subject_id\":\"" + otherSubject + "\"}");
    HttpResponse<String> lesson =
        call(
            admin,
            "POST",
            "/v1/teaching-schedules",
            null,
            lessonBody(otherTeacherId, otherOffering));
    assertThat(lesson.statusCode()).as(lesson.body()).isEqualTo(201);
    UserId substitute = seedUser(Role.TEACHER, "sub");

    CountDownLatch start = new CountDownLatch(1);
    List<Future<HttpResponse<String>>> results = new ArrayList<>();
    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
      results.add(
          executor.submit(
              () -> {
                start.await();
                return createWith(teacher, offeringId, date, substitute);
              }));
      results.add(
          executor.submit(
              () -> {
                start.await();
                return createWith(otherTeacher, otherOffering, date, substitute);
              }));
      start.countDown();
    }
    List<Integer> statuses = new ArrayList<>();
    String conflictCode = null;
    for (Future<HttpResponse<String>> result : results) {
      HttpResponse<String> response = result.get();
      statuses.add(response.statusCode());
      if (response.statusCode() == 409) {
        conflictCode =
            json.readTree(response.body()).get("conflicts").get(0).get("code").asString();
      }
    }

    assertThat(statuses).containsExactlyInAnyOrder(201, 409);
    assertThat(conflictCode).isEqualTo("SUBSTITUTE_SCHEDULE_CONFLICT");
    assertThat(
            firestore
                .document("schedule_locks/teacher_" + substitute.value() + "_" + date)
                .get()
                .get()
                .get("entries"))
        .asList()
        .hasSize(1);
  }

  @Test
  void theSubstituteIsSetAndRemovedOverHttp() throws Exception {
    String id = json.readTree(create(teacher, null).body()).get("id").asString();
    String path = "/v1/substitutions/" + id + "/substitute";

    HttpRequest put =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
            .header("Authorization", "Bearer " + teacher)
            .header("Content-Type", "application/json")
            .header("If-Match", "\"1\"")
            .PUT(
                HttpRequest.BodyPublishers.ofString(
                    "{\"substitute_teacher_id\":\""
                        + otherTeacherId.value()
                        + "\",\"has_activity_declaration\":true}"))
            .build();
    HttpResponse<String> set = http.send(put, HttpResponse.BodyHandlers.ofString());

    assertThat(set.statusCode()).as(set.body()).isEqualTo(200);
    assertThat(json.readTree(set.body()).get("substitution").get("status").asString())
        .isEqualTo("WAITING_CONFIRMATION");
    assertThat(
            firestore
                .document("substitutions/" + id + "/private/details")
                .get()
                .get()
                .get("reader_ids"))
        .isEqualTo(List.of(teacherId.value(), otherTeacherId.value()));

    HttpRequest delete =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
            .header("Authorization", "Bearer " + teacher)
            .header("If-Match", "\"2\"")
            .DELETE()
            .build();
    HttpResponse<String> removed = http.send(delete, HttpResponse.BodyHandlers.ofString());

    assertThat(removed.statusCode()).as(removed.body()).isEqualTo(200);
    assertThat(json.readTree(removed.body()).get("substitution").get("status").asString())
        .isEqualTo("PENDING_SUBSTITUTE");
    assertThat(
            firestore
                .document("schedule_locks/teacher_" + otherTeacherId.value() + "_" + date)
                .get()
                .get()
                .get("entries"))
        .asList()
        .isEmpty();
  }

  @Test
  void theSubstituteAcceptsOverHttpAndEveryEntryIsConfirmed() throws Exception {
    String id = createdWithSubstitute(otherTeacherId);

    HttpResponse<String> accepted =
        command(otherTeacher, "/v1/substitutions/" + id + "/accept", "\"1\"", null);

    assertThat(accepted.statusCode()).as(accepted.body()).isEqualTo(200);
    assertThat(accepted.headers().firstValue("ETag")).hasValue("\"2\"");
    JsonNode result = json.readTree(accepted.body());
    assertThat(result.get("acted_on_behalf").asBoolean()).isFalse();
    assertThat(result.get("substitution").get("status").asString()).isEqualTo("CONFIRMED");
    DocumentSnapshot doc = firestore.document("substitutions/" + id).get().get();
    assertThat(doc.getString("confirmed_by_id")).isEqualTo(otherTeacherId.value());
    assertThat(doc.getTimestamp("confirmed_at")).isNotNull();
    for (String lock :
        List.of(
            "teacher_" + teacherId.value(),
            "teacher_" + otherTeacherId.value(),
            "class_" + classId)) {
      assertThat(entries(lock))
          .singleElement()
          .satisfies(entry -> assertThat(entry).containsEntry("confirmed", true));
    }
  }

  @Test
  void anAdminDeclinesOnBehalfAndTheReasonGoesToReleases() throws Exception {
    String id = createdWithSubstitute(otherTeacherId);

    HttpResponse<String> declined =
        command(
            admin,
            "/v1/substitutions/" + id + "/decline",
            "\"1\"",
            "{\"decline_reason\":\"Avisou por telefone\"}");

    assertThat(declined.statusCode()).as(declined.body()).isEqualTo(200);
    JsonNode result = json.readTree(declined.body());
    assertThat(result.get("acted_on_behalf").asBoolean()).isTrue();
    assertThat(result.get("substitution").get("status").asString()).isEqualTo("PENDING_SUBSTITUTE");
    assertThat(entries("teacher_" + otherTeacherId.value())).isEmpty();
    List<QueryDocumentSnapshot> releases =
        firestore.collection("substitutions/" + id + "/releases").get().get().getDocuments();
    assertThat(releases)
        .singleElement()
        .satisfies(
            release -> {
              assertThat(release.get("reader_ids"))
                  .isEqualTo(List.of(teacherId.value(), otherTeacherId.value()));
              assertThat(release.getString("acted_by_id")).isNotNull();
            });
    HttpResponse<String> detail = call(teacher, "GET", "/v1/substitutions/" + id, null, null);
    assertThat(json.readTree(detail.body()).get("last_release").get("reason").asString())
        .isEqualTo("Avisou por telefone");
    HttpResponse<String> retry =
        command(
            admin,
            "/v1/substitutions/" + id + "/decline",
            "\"1\"",
            "{\"decline_reason\":\"Avisou por telefone\"}");
    assertThat(retry.statusCode()).as(retry.body()).isEqualTo(200);
    assertThat(firestore.collection("substitutions/" + id + "/releases").get().get().size())
        .isEqualTo(1);
  }

  @Test
  void twoVolunteersAtOnceGetOneConfirmedSubstitutionAndOneConflict() throws Exception {
    LocalDate later = date.plusWeeks(1);
    HttpResponse<String> created =
        call(
            teacher,
            "POST",
            "/v1/substitutions",
            null,
            "{\"subject_offering_id\":\""
                + offeringId
                + "\",\"substitution_date\":\""
                + later
                + "\",\"time_slot_ids\":[\""
                + slotId
                + "\"],\"justification\":\"x\",\"substitution_type\":\"ACTIVITY_APPLICATION\",\"has_activity_declaration\":true}");
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    String id = json.readTree(created.body()).get("id").asString();
    UserId thirdId = seedUser(Role.TEACHER, "vol");
    String third = signedIn(thirdId);

    CountDownLatch start = new CountDownLatch(1);
    List<Future<HttpResponse<String>>> results = new ArrayList<>();
    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
      for (String volunteer : List.of(otherTeacher, third)) {
        results.add(
            executor.submit(
                () -> {
                  start.await();
                  return command(
                      volunteer, "/v1/substitutions/" + id + "/volunteer", "\"1\"", null);
                }));
      }
      start.countDown();
    }
    List<Integer> statuses = new ArrayList<>();
    for (Future<HttpResponse<String>> result : results) {
      statuses.add(result.get().statusCode());
    }

    assertThat(statuses).as(results.getFirst().get().body()).containsExactlyInAnyOrder(200, 412);
    DocumentSnapshot doc = firestore.document("substitutions/" + id).get().get();
    assertThat(doc.getString("status")).isEqualTo("CONFIRMED");
    String winner = doc.getString("substitute_teacher_id");
    assertThat(doc.getString("confirmed_by_id")).isEqualTo(winner);
    assertThat(
            entries("teacher_" + otherTeacherId.value(), later).size()
                + entries("teacher_" + thirdId.value(), later).size())
        .isEqualTo(1);
    assertThat(entries("teacher_" + winner, later))
        .singleElement()
        .satisfies(entry -> assertThat(entry).containsEntry("confirmed", true));
    assertThat(
            firestore
                .collection("notifications")
                .whereEqualTo("type", "SUBSTITUTE_VOLUNTEERED")
                .get()
                .get()
                .getDocuments()
                .stream()
                .map(n -> n.getString("user_id"))
                .toList())
        .containsExactlyInAnyOrder(teacherId.value(), adminId.value());
    assertThat(
            command(teacher, "/v1/substitutions/" + id + "/volunteer", "\"2\"", null).statusCode())
        .isEqualTo(409);
    String winnerToken = winner.equals(otherTeacherId.value()) ? otherTeacher : third;
    assertThat(
            command(winnerToken, "/v1/substitutions/" + id + "/volunteer", "\"1\"", null)
                .statusCode())
        .isEqualTo(200);
  }

  @Test
  void anAcceptanceAndAChangeOfSubstituteAtOnceGetExactlyOneSuccess() throws Exception {
    String id = createdWithSubstitute(otherTeacherId);
    UserId third = seedUser(Role.TEACHER, "sub");

    CountDownLatch start = new CountDownLatch(1);
    List<Future<HttpResponse<String>>> results = new ArrayList<>();
    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
      results.add(
          executor.submit(
              () -> {
                start.await();
                return command(otherTeacher, "/v1/substitutions/" + id + "/accept", "\"1\"", null);
              }));
      results.add(
          executor.submit(
              () -> {
                start.await();
                return http.send(
                    HttpRequest.newBuilder(
                            URI.create(
                                "http://localhost:"
                                    + port
                                    + "/v1/substitutions/"
                                    + id
                                    + "/substitute"))
                        .header("Authorization", "Bearer " + teacher)
                        .header("Content-Type", "application/json")
                        .header("If-Match", "\"1\"")
                        .PUT(
                            HttpRequest.BodyPublishers.ofString(
                                "{\"substitute_teacher_id\":\""
                                    + third.value()
                                    + "\",\"has_activity_declaration\":true}"))
                        .build(),
                    HttpResponse.BodyHandlers.ofString());
              }));
      start.countDown();
    }
    List<Integer> statuses = new ArrayList<>();
    for (Future<HttpResponse<String>> result : results) {
      statuses.add(result.get().statusCode());
    }

    assertThat(statuses).containsExactlyInAnyOrder(200, 412);
    assertThat(
            entries("teacher_" + otherTeacherId.value()).size()
                + entries("teacher_" + third.value()).size())
        .isEqualTo(1);
  }

  @Test
  void aLessonGivenToTheSubstituteFlagsTheSubstitutionAndChangesNothingElse() throws Exception {
    String id = createdWithSubstitute(otherTeacherId);
    String otherClass =
        created(
            "/v1/classes",
            "{\"course_id\":\"" + courseId + "\",\"name\":\"2º Ano\",\"year\":2026}");
    String otherSubject = created("/v1/subjects", "{\"name\":\"Química\"}");
    String otherOffering =
        created(
            "/v1/subject-offerings",
            "{\"class_id\":\"" + otherClass + "\",\"subject_id\":\"" + otherSubject + "\"}");

    HttpResponse<String> lesson =
        call(
            admin,
            "POST",
            "/v1/teaching-schedules",
            null,
            lessonBody(otherTeacherId, otherOffering));

    assertThat(lesson.statusCode()).as(lesson.body()).isEqualTo(201);
    assertThat(json.readTree(lesson.body()).get("review_flagged_count").asLong()).isEqualTo(1);
    JsonNode detail =
        json.readTree(call(teacher, "GET", "/v1/substitutions/" + id, null, null).body());
    assertThat(detail.get("review_required").asBoolean()).isTrue();
    assertThat(detail.get("review_reason_code").asString())
        .isEqualTo("SUBSTITUTE_REGULAR_CLASS_CONFLICT");
    assertThat(detail.get("status").asString()).isEqualTo("WAITING_CONFIRMATION");
    assertThat(detail.get("version").asLong()).isEqualTo(1);
    assertThat(firestore.collection("maintenance_tasks").get().get().getDocuments())
        .hasSize(2)
        .allSatisfy(task -> assertThat(task.getString("status")).isEqualTo("DONE"));
  }

  @Test
  void deactivatingTheClassFlagsItsSubstitutionsInsteadOfCancellingThem() throws Exception {
    String id = json.readTree(create(teacher, null).body()).get("id").asString();
    String impact = "/v1/classes/" + classId + "/deactivation-impact";
    assertThat(
            json.readTree(call(admin, "GET", impact, null, null).body())
                .get("future_substitutions_count")
                .asLong())
        .isEqualTo(1);

    HttpResponse<String> deactivated =
        patch(admin, "/v1/classes/" + classId, "\"1\"", "{\"is_active\":false}");

    assertThat(deactivated.statusCode()).as(deactivated.body()).isEqualTo(200);
    JsonNode detail =
        json.readTree(call(teacher, "GET", "/v1/substitutions/" + id, null, null).body());
    assertThat(detail.get("review_reason_code").asString()).isEqualTo("INACTIVE_REFERENCE");
    assertThat(detail.get("status").asString()).isEqualTo("PENDING_SUBSTITUTE");
  }

  @Test
  void deactivatingTheSubstituteAndThenTheRequesterCascadesOverHttp() throws Exception {
    String id = createdWithSubstitute(date.plusWeeks(1), otherTeacherId);
    String impact = "/v1/users/" + otherTeacherId.value() + "/deactivation-impact";
    assertThat(
            json.readTree(call(admin, "GET", impact, null, null).body())
                .get("substitute_open_count")
                .asLong())
        .isEqualTo(1);

    HttpResponse<String> substituteOff =
        patch(admin, "/v1/users/" + otherTeacherId.value(), "\"1\"", "{\"is_active\":false}");

    assertThat(substituteOff.statusCode()).as(substituteOff.body()).isEqualTo(200);
    JsonNode left = json.readTree(call(admin, "GET", "/v1/substitutions/" + id, null, null).body());
    assertThat(left.get("status").asString()).isEqualTo("PENDING_SUBSTITUTE");
    assertThat(left.get("substitute_teacher_id").isNull()).isTrue();

    HttpResponse<String> requesterOff =
        patch(admin, "/v1/users/" + teacherId.value(), "\"1\"", "{\"is_active\":false}");

    assertThat(requesterOff.statusCode()).as(requesterOff.body()).isEqualTo(200);
    JsonNode cancelled =
        json.readTree(call(admin, "GET", "/v1/substitutions/" + id, null, null).body());
    assertThat(cancelled.get("status").asString()).isEqualTo("CANCELLED");
    assertThat(cancelled.get("cancellation_reason_code").asString())
        .isEqualTo("REQUESTER_DEACTIVATED");
    assertThat(cancelled.get("cancellation_reason").isNull()).isTrue();
    assertThat(cancelled.get("cancelled_by_id").isNull()).isTrue();
    assertThat(
            firestore.document("substitutions/" + id).get().get().getString("cancellation_reason"))
        .isNull();
  }

  @Test
  void aClassSwapHoldsBothSidesAndTheSwapTeacherAcceptsIt() throws Exception {
    Swap swap = otherTeachesMathematicsInTheClass();
    String original = "teacher_" + teacherId.value();
    String swapTeacher = "teacher_" + otherTeacherId.value();

    JsonNode candidates =
        json.readTree(
            call(
                    teacher,
                    "POST",
                    "/v1/substitutions/candidates",
                    null,
                    "{\"mode\":\"SWAP\",\"subject_offering_id\":\""
                        + offeringId
                        + "\",\"date\":\""
                        + date
                        + "\",\"time_slot_ids\":[\""
                        + slotId
                        + "\"]}")
                .body());
    assertThat(candidates.get("items").valueStream().map(i -> i.get("teacher_id").asString()))
        .containsExactly(otherTeacherId.value());

    HttpResponse<String> created = createSwap(swap);

    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    JsonNode body = json.readTree(created.body());
    String id = body.get("id").asString();
    assertThat(body.get("substitution_type").asString()).isEqualTo("CLASS_SWAP");
    assertThat(body.get("status").asString()).isEqualTo("WAITING_CONFIRMATION");
    assertThat(body.get("substitute_teacher_id").asString()).isEqualTo(otherTeacherId.value());
    assertThat(body.get("swap_date").asString()).isEqualTo(swap.date().toString());
    assertThat(body.get("swap_start_time").asString()).isEqualTo("08:20");
    assertThat(body.get("class_swap").get("swap_subject_name").asString()).isEqualTo("Matemática");
    DocumentSnapshot doc = firestore.document("substitutions/" + id).get().get();
    assertThat(doc.get("participant_ids"))
        .isEqualTo(List.of(teacherId.value(), otherTeacherId.value()));
    assertThat(doc.get("week_starts"))
        .isEqualTo(
            List.of(
                date.with(DayOfWeek.MONDAY).toString(),
                swap.date().with(DayOfWeek.MONDAY).toString()));
    assertThat(doc.getTimestamp("completes_at").toDate().toInstant())
        .isEqualTo(swap.date().atTime(9, 10).atZone(ZoneId.of("America/Sao_Paulo")).toInstant());
    @SuppressWarnings("unchecked")
    Map<String, Object> side = (Map<String, Object>) doc.get("class_swap");
    assertThat(side).containsEntry("swap_teacher_id", otherTeacherId.value());
    assertThat(entries(original, date)).extracting(e -> e.get("role")).containsExactly("REQUESTER");
    assertThat(entries(swapTeacher, date))
        .extracting(e -> e.get("role"))
        .containsExactly("SUBSTITUTE");
    assertThat(entries(original, swap.date()))
        .extracting(e -> e.get("role"))
        .containsExactly("SWAP_REQUESTER");
    assertThat(entries(swapTeacher, swap.date()))
        .extracting(e -> e.get("role"))
        .containsExactly("SWAP_ABSENT");
    assertThat(entries("class_" + classId, swap.date()))
        .extracting(e -> e.get("side"))
        .containsExactly("SWAP");

    HttpResponse<String> accepted =
        command(otherTeacher, "/v1/substitutions/" + id + "/accept", "\"1\"", null);

    assertThat(accepted.statusCode()).as(accepted.body()).isEqualTo(200);
    for (LocalDate day : List.of(date, swap.date())) {
      for (String lock : List.of(original, swapTeacher, "class_" + classId)) {
        assertThat(entries(lock, day))
            .allSatisfy(e -> assertThat(e).containsEntry("confirmed", true));
      }
    }
  }

  @Test
  void aConflictOnTheSwapSideAnswers409WithSideSwap() throws Exception {
    Swap swap = otherTeachesMathematicsInTheClass();
    HttpResponse<String> hers =
        call(
            otherTeacher,
            "POST",
            "/v1/substitutions",
            null,
            "{\"subject_offering_id\":\""
                + swap.offeringId()
                + "\",\"substitution_date\":\""
                + swap.date()
                + "\",\"time_slot_ids\":[\""
                + swap.slotId()
                + "\"],\"justification\":\"x\",\"substitution_type\":\"ACTIVITY_APPLICATION\",\"has_activity_declaration\":true}");
    assertThat(hers.statusCode()).as(hers.body()).isEqualTo(201);

    HttpResponse<String> response = createSwap(swap);

    assertThat(response.statusCode()).as(response.body()).isEqualTo(409);
    JsonNode conflict = json.readTree(response.body()).get("conflicts").get(0);
    assertThat(conflict.get("code").asString()).isEqualTo("CLASS_SCHEDULE_CONFLICT");
    assertThat(conflict.get("side").asString()).isEqualTo("SWAP");
    assertThat(conflict.get("date").asString()).isEqualTo(swap.date().toString());
  }

  @Test
  void aDeclineUndoesTheSwapSideAndFreesItsTime() throws Exception {
    Swap swap = otherTeachesMathematicsInTheClass();
    String id = json.readTree(createSwap(swap).body()).get("id").asString();

    HttpResponse<String> declined =
        command(
            otherTeacher,
            "/v1/substitutions/" + id + "/decline",
            "\"1\"",
            "{\"decline_reason\":\"Tenho banca\"}");

    assertThat(declined.statusCode()).as(declined.body()).isEqualTo(200);
    JsonNode substitution = json.readTree(declined.body()).get("substitution");
    assertThat(substitution.get("status").asString()).isEqualTo("PENDING_SUBSTITUTE");
    assertThat(substitution.get("substitution_type").asString()).isEqualTo("CLASS_SWAP");
    assertThat(substitution.get("class_swap").isNull()).isTrue();
    assertThat(firestore.document("substitutions/" + id).get().get().get("class_swap")).isNull();
    assertThat(entries("teacher_" + otherTeacherId.value(), swap.date())).isEmpty();
    assertThat(entries("class_" + classId, swap.date())).isEmpty();
  }

  @Test
  void aClassSwapIsMovedAndThenBecomesAnActivityOverHttp() throws Exception {
    Swap swap = otherTeachesMathematicsInTheClass();
    String id = json.readTree(createSwap(swap).body()).get("id").asString();
    String swapTeacher = "teacher_" + otherTeacherId.value();
    LocalDate later = swap.date().plusWeeks(1);

    HttpResponse<String> moved =
        patch(
            teacher,
            "/v1/substitutions/" + id,
            "\"1\"",
            "{\"class_swap\":{\"swap_teacher_id\":\""
                + otherTeacherId.value()
                + "\",\"swap_subject_offering_id\":\""
                + swap.offeringId()
                + "\",\"swap_date\":\""
                + later
                + "\",\"swap_time_slot_ids\":[\""
                + swap.slotId()
                + "\"]}}");

    assertThat(moved.statusCode()).as(moved.body()).isEqualTo(200);
    assertThat(json.readTree(moved.body()).get("substitution").get("swap_date").asString())
        .isEqualTo(later.toString());
    assertThat(entries(swapTeacher, swap.date())).isEmpty();
    assertThat(entries(swapTeacher, later))
        .extracting(e -> e.get("role"))
        .containsExactly("SWAP_ABSENT");

    HttpResponse<String> activity =
        patch(
            teacher,
            "/v1/substitutions/" + id,
            "\"2\"",
            "{\"substitution_type\":\"ACTIVITY_APPLICATION\",\"has_activity_declaration\":true}");

    assertThat(activity.statusCode()).as(activity.body()).isEqualTo(200);
    JsonNode body = json.readTree(activity.body()).get("substitution");
    assertThat(body.get("substitution_type").asString()).isEqualTo("ACTIVITY_APPLICATION");
    assertThat(body.get("substitute_teacher_id").asString()).isEqualTo(otherTeacherId.value());
    assertThat(body.get("class_swap").isNull()).isTrue();
    DocumentSnapshot doc = firestore.document("substitutions/" + id).get().get();
    assertThat(doc.get("class_swap")).isNull();
    assertThat(doc.get("week_starts")).isEqualTo(List.of(date.with(DayOfWeek.MONDAY).toString()));
    assertThat(entries(swapTeacher, later)).isEmpty();
    assertThat(entries("class_" + classId, later)).isEmpty();
  }

  @Test
  void aSwapLessonLeavingTheTimetableFlagsTheSwapSide() throws Exception {
    Swap swap = otherTeachesMathematicsInTheClass();
    String id = json.readTree(createSwap(swap).body()).get("id").asString();

    HttpResponse<String> deactivated =
        patch(admin, "/v1/teaching-schedules/" + swap.lessonId(), "\"1\"", "{\"is_active\":false}");

    assertThat(deactivated.statusCode()).as(deactivated.body()).isEqualTo(200);
    JsonNode detail =
        json.readTree(call(teacher, "GET", "/v1/substitutions/" + id, null, null).body());
    assertThat(detail.get("review_reason_code").asString())
        .isEqualTo("SWAP_LESSON_NOT_IN_SCHEDULE");
    assertThat(detail.get("review_side").asString()).isEqualTo("SWAP");
    assertThat(firestore.document("substitutions/" + id).get().get().getString("review_side"))
        .isEqualTo("SWAP");
  }

  @Test
  void aSubstitutionThatReliesOnTheSwapBlocksItUntilItIsCancelled() throws Exception {
    Swap swap = otherTeachesMathematicsInTheClass();
    String s1 = confirmedSwap(swap);

    HttpResponse<String> received = giveAwayTheReceivedLesson(swap);

    assertThat(received.statusCode()).as(received.body()).isEqualTo(201);
    String s2 = json.readTree(received.body()).get("id").asString();
    assertThat(json.readTree(received.body()).get("relies_on_ids").get(0).asString()).isEqualTo(s1);
    JsonNode dependent =
        json.readTree(call(teacher, "GET", "/v1/substitutions/" + s1, null, null).body())
            .get("dependents")
            .get(0);
    assertThat(dependent.get("substitution_id").asString()).isEqualTo(s2);
    assertThat(dependent.get("requester_id").asString()).isEqualTo(otherTeacherId.value());
    assertThat(dependent.get("substitute_id").isNull()).isTrue();
    assertThat(dependent.get("status").asString()).isEqualTo("PENDING_SUBSTITUTE");
    assertThat(entries("teacher_" + otherTeacherId.value(), date))
        .filteredOn(entry -> s2.equals(entry.get("substitution_id")))
        .extracting(entry -> entry.get("relies_on_id"))
        .containsExactly(s1);
    assertThat(firestore.document("substitutions/" + s1).get().get().getLong("version"))
        .isEqualTo(2);

    HttpResponse<String> blocked = cancelSwap(s1);

    assertThat(blocked.statusCode()).as(blocked.body()).isEqualTo(409);
    JsonNode problem = json.readTree(blocked.body());
    assertThat(problem.get("code").asString()).isEqualTo("DEPENDENT_SUBSTITUTION_EXISTS");
    assertThat(problem.get("conflicts").get(0).get("code").asString())
        .isEqualTo("DEPENDENT_SUBSTITUTION");
    assertThat(problem.get("conflicts").get(0).get("conflicting_substitution_id").asString())
        .isEqualTo(s2);

    HttpResponse<String> cancelled =
        command(
            otherTeacher,
            "/v1/substitutions/" + s2 + "/cancel",
            "\"1\"",
            "{\"cancellation_reason\":\"Banca adiada\"}");
    assertThat(cancelled.statusCode()).as(cancelled.body()).isEqualTo(200);
    assertThat(cancelSwap(s1).statusCode()).isEqualTo(200);
  }

  @Test
  void aDependentAndTheCancellationOfItsSwapAtOnceNeverBreakTheIndex() throws Exception {
    Swap swap = otherTeachesMathematicsInTheClass();
    String s1 = confirmedSwap(swap);
    CountDownLatch start = new CountDownLatch(1);
    Future<HttpResponse<String>> dependent;
    Future<HttpResponse<String>> cancellation;
    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
      dependent =
          executor.submit(
              () -> {
                start.await();
                return giveAwayTheReceivedLesson(swap);
              });
      cancellation =
          executor.submit(
              () -> {
                start.await();
                return cancelSwap(s1);
              });
      start.countDown();
    }

    DocumentSnapshot swapDoc = firestore.document("substitutions/" + s1).get().get();
    if (dependent.get().statusCode() == 201) {
      assertThat(cancellation.get().statusCode()).isEqualTo(409);
      assertThat(swapDoc.getString("status")).isEqualTo("CONFIRMED");
      assertThat((List<?>) swapDoc.get("dependents")).hasSize(1);
    } else {
      assertThat(dependent.get().statusCode()).as(dependent.get().body()).isEqualTo(422);
      assertThat(cancellation.get().statusCode()).isEqualTo(200);
      assertThat(swapDoc.getString("status")).isEqualTo("CANCELLED");
    }
  }

  @Test
  void theOccurrencesShowTheLessonsAConfirmedSwapMoved() throws Exception {
    Swap swap = otherTeachesMathematicsInTheClass();
    confirmedSwap(swap);

    HttpResponse<String> occurrences =
        call(
            otherTeacher,
            "GET",
            "/v1/teachers/"
                + otherTeacherId.value()
                + "/schedule-occurrences?date_from="
                + date
                + "&date_to="
                + swap.date(),
            null,
            null);

    assertThat(occurrences.statusCode()).as(occurrences.body()).isEqualTo(200);
    JsonNode items = json.readTree(occurrences.body()).get("items");
    assertThat(items).hasSize(1);
    assertThat(items.get(0).get("date").asString()).isEqualTo(date.toString());
    assertThat(items.get(0).get("time_slots")).hasSize(2);
  }

  @Test
  void theHistoryListsNewestFirstWithTheCancelledAndPagesByCursor() throws Exception {
    String first = json.readTree(create(teacher, null).body()).get("id").asString();
    String later = createdWithSubstitute(date.plusWeeks(1), otherTeacherId);
    HttpResponse<String> cancelled =
        command(
            teacher,
            "/v1/substitutions/" + first + "/cancel",
            "\"1\"",
            "{\"cancellation_reason\":\"Viagem\"}");
    assertThat(cancelled.statusCode()).as(cancelled.body()).isEqualTo(200);

    JsonNode all = history("");

    assertThat(ids(all)).containsExactly(later, first);
    assertThat(all.get("items").get(1).get("status").asString()).isEqualTo("CANCELLED");
    assertThat(all.get("items").get(0).has("justification")).isFalse();
    assertThat(all.get("next_cursor").isNull()).isTrue();
    assertThat(
            ids(
                history(
                    "?teacher_id="
                        + otherTeacherId.value()
                        + "&status=WAITING_CONFIRMATION&status=CONFIRMED")))
        .containsExactly(later);
    JsonNode page = history("?limit=1");
    assertThat(ids(page)).containsExactly(later);
    JsonNode next = history("?limit=1&cursor=" + page.get("next_cursor").asString());
    assertThat(ids(next)).containsExactly(first);
    assertThat(next.get("next_cursor").isNull()).isTrue();
  }

  @Test
  void theHistoryKeepsTheNamesOfTheTime() throws Exception {
    String id = json.readTree(create(teacher, null).body()).get("id").asString();

    HttpResponse<String> renamed =
        patch(admin, "/v1/users/" + teacherId.value(), "\"1\"", "{\"name\":\"Ana Renomeada\"}");

    assertThat(renamed.statusCode()).as(renamed.body()).isEqualTo(200);
    JsonNode item = history("?teacher_id=" + teacherId.value()).get("items").get(0);
    assertThat(item.get("id").asString()).isEqualTo(id);
    assertThat(item.get("requester_name").asString()).isEqualTo(teacherId.value());
  }

  @Test
  void aMalformedHistoryQueryAnswers400OnItsFields() throws Exception {
    HttpResponse<String> response =
        call(teacher, "GET", "/v1/substitutions?limit=0&date_from=14-10-2026", null, null);

    assertThat(response.statusCode()).as(response.body()).isEqualTo(400);
    JsonNode problem = json.readTree(response.body());
    assertThat(problem.get("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(problem.get("errors").valueStream().map(error -> error.get("field").asString()))
        .containsExactlyInAnyOrder("date_from", "limit");
  }

  @Test
  void aLessonLeftWithoutASubstituteIsAnnouncedToWhoIsFreeOnTheNewApp() throws Exception {
    UserId oldAppId = seedUser(Role.TEACHER, "old");
    String oldApp = signedIn(oldAppId);
    for (String[] device :
        List.of(
            new String[] {otherTeacher, "phone-new", "1.1.0"},
            new String[] {oldApp, "phone-old", "1.0.0"},
            new String[] {admin, "phone-adm", "1.1.0"})) {
      HttpResponse<String> registered =
          call(
              device[0],
              "PUT",
              "/v1/me/devices/" + device[1],
              null,
              "{\"fcm_token\":\"t-"
                  + device[1]
                  + "\",\"platform\":\"ANDROID\",\"app_version\":\""
                  + device[2]
                  + "\"}");
      assertThat(registered.statusCode()).as(registered.body()).isEqualTo(204);
    }
    HttpResponse<String> created =
        call(
            teacher,
            "POST",
            "/v1/substitutions",
            null,
            "{\"subject_offering_id\":\""
                + offeringId
                + "\",\"substitution_date\":\""
                + date.plusWeeks(1)
                + "\",\"time_slot_ids\":[\""
                + slotId
                + "\"],\"justification\":\"x\",\"substitution_type\":\"ACTIVITY_APPLICATION\",\"has_activity_declaration\":true}");
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    String id = json.readTree(created.body()).get("id").asString();

    List<QueryDocumentSnapshot> needed =
        firestore
            .collection("notifications")
            .whereEqualTo("type", "SUBSTITUTE_NEEDED")
            .get()
            .get()
            .getDocuments();
    assertThat(needed)
        .singleElement()
        .satisfies(
            n -> {
              assertThat(n.getId()).isEqualTo("sn_" + id + "_1_" + otherTeacherId.value());
              assertThat(n.getString("user_id")).isEqualTo(otherTeacherId.value());
              assertThat(n.getString("substitution_id")).isEqualTo(id);
              assertThat(n.getString("title")).isEqualTo("Aula sem substituto no seu horário");
            });
    assertThat(firestore.collection("substitute_needed_tasks").get().get().isEmpty()).isTrue();

    HttpResponse<String> tick =
        job(SchedulerTokens.valid(SchedulerTokens.INVOKER), "/internal/jobs/tick");
    assertThat(tick.statusCode()).as(tick.body()).isEqualTo(200);
    assertThat(json.readTree(tick.body()).get("substitute_needed_tasks_done").asLong()).isZero();
  }

  @Test
  void theNotificationsAreWrittenWithEachCommandAndTheirPushGoesToTheRegisteredDevice()
      throws Exception {
    HttpResponse<String> registered =
        call(
            otherTeacher,
            "PUT",
            "/v1/me/devices/phone-1",
            null,
            "{\"fcm_token\":\"token-1\",\"platform\":\"ANDROID\",\"app_version\":\"1.0.0\"}");
    assertThat(registered.statusCode()).as(registered.body()).isEqualTo(204);
    String id = json.readTree(create(teacher, null).body()).get("id").asString();
    HttpResponse<String> set =
        http.send(
            HttpRequest.newBuilder(
                    URI.create(
                        "http://localhost:" + port + "/v1/substitutions/" + id + "/substitute"))
                .header("Authorization", "Bearer " + teacher)
                .header("Content-Type", "application/json")
                .header("If-Match", "\"1\"")
                .PUT(
                    HttpRequest.BodyPublishers.ofString(
                        "{\"substitute_teacher_id\":\""
                            + otherTeacherId.value()
                            + "\",\"has_activity_declaration\":true}"))
                .build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(set.statusCode()).as(set.body()).isEqualTo(200);
    HttpResponse<String> declined =
        command(
            otherTeacher,
            "/v1/substitutions/" + id + "/decline",
            "\"2\"",
            "{\"decline_reason\":\"Tenho reunião\"}");
    assertThat(declined.statusCode()).as(declined.body()).isEqualTo(200);

    List<QueryDocumentSnapshot> notifications =
        firestore
            .collection("notifications")
            .whereEqualTo("substitution_id", id)
            .get()
            .get()
            .getDocuments();
    assertThat(notifications)
        .extracting(doc -> doc.getString("user_id") + " " + doc.getString("type"))
        .containsExactlyInAnyOrder(
            adminId.value() + " ADMIN_PENDING_SUBSTITUTE",
            otherTeacherId.value() + " SUBSTITUTE_REQUESTED",
            teacherId.value() + " SUBSTITUTE_DECLINED",
            adminId.value() + " ADMIN_PENDING_SUBSTITUTE");
    assertThat(notifications)
        .allSatisfy(
            doc -> {
              assertThat(doc.getString("title") + doc.getString("message"))
                  .doesNotContain("Consulta médica", "Tenho reunião");
              assertThat(doc.getBoolean("is_read")).isFalse();
              assertThat(instant(doc.getTimestamp("expires_at")))
                  .isEqualTo(
                      instant(doc.getTimestamp("created_at"))
                          .atZone(ZoneId.of("America/Sao_Paulo"))
                          .plusMonths(12)
                          .toInstant());
              assertThat(doc.get("delivery.push_status"))
                  .isEqualTo(
                      doc.getString("user_id").equals(otherTeacherId.value()) ? "SENT" : "SKIPPED");
            });

    HttpResponse<String> readAll = call(teacher, "POST", "/v1/notifications/read-all", null, null);
    assertThat(readAll.statusCode()).as(readAll.body()).isEqualTo(204);
    assertThat(
            firestore
                .collection("notifications")
                .whereEqualTo("is_read", true)
                .get()
                .get()
                .getDocuments())
        .singleElement()
        .satisfies(
            doc -> {
              assertThat(doc.getString("user_id")).isEqualTo(teacherId.value());
              assertThat(doc.getTimestamp("read_at")).isNotNull();
            });
  }

  @Test
  void aDeviceIsTakenOverByTheNextUserAndRemovedOnlyByItsOwner() throws Exception {
    String path = "/v1/me/devices/shared-1";
    assertThat(
            call(teacher, "PUT", path, null, "{\"fcm_token\":\"token-1\",\"platform\":\"ANDROID\"}")
                .statusCode())
        .isEqualTo(204);
    assertThat(
            call(
                    otherTeacher,
                    "PUT",
                    path,
                    null,
                    "{\"fcm_token\":\"token-2\",\"platform\":\"ANDROID\"}")
                .statusCode())
        .isEqualTo(204);
    DocumentSnapshot device = firestore.document("devices/shared-1").get().get();
    assertThat(device.getString("user_id")).isEqualTo(otherTeacherId.value());
    assertThat(device.getString("fcm_token")).isEqualTo("token-2");

    assertThat(call(teacher, "DELETE", path, null, null).statusCode()).isEqualTo(204);
    assertThat(firestore.document("devices/shared-1").get().get().exists()).isTrue();
    assertThat(call(otherTeacher, "DELETE", path, null, null).statusCode()).isEqualTo(204);
    assertThat(firestore.document("devices/shared-1").get().get().exists()).isFalse();
    assertThat(call(otherTeacher, "DELETE", path, null, null).statusCode()).isEqualTo(204);

    HttpResponse<String> invalid =
        call(teacher, "PUT", path, null, "{\"fcm_token\":\"\",\"platform\":\"WINDOWS\"}");
    assertThat(invalid.statusCode()).as(invalid.body()).isEqualTo(400);
    assertThat(
            json.readTree(invalid.body())
                .get("errors")
                .valueStream()
                .map(error -> error.get("field").asString()))
        .containsExactlyInAnyOrder("fcm_token", "platform");
  }

  @Test
  void theAdminExportsTheCsvWithTheJustificationAndATeacherCannot() throws Exception {
    HttpResponse<String> created = create(teacher, null);
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    String range = "?date_from=" + date + "&date_to=" + date;

    HttpResponse<String> summary =
        call(admin, "GET", "/v1/exports/substitutions/summary" + range, null, null);
    assertThat(summary.statusCode()).as(summary.body()).isEqualTo(200);
    assertThat(json.readTree(summary.body()).get("total_count").asLong()).isEqualTo(1);

    HttpResponse<String> csv =
        call(admin, "GET", "/v1/exports/substitutions.csv" + range, null, null);

    assertThat(csv.statusCode()).as(csv.body()).isEqualTo(200);
    assertThat(csv.headers().firstValue("Content-Type"))
        .hasValueSatisfying(
            type -> assertThat(type).startsWith("text/csv").containsIgnoringCase("charset=utf-8"));
    assertThat(csv.headers().firstValue("Content-Disposition"))
        .hasValueSatisfying(
            value ->
                assertThat(value)
                    .contains("attachment")
                    .contains("substituicoes_" + date + "_" + date + ".csv"));
    assertThat(csv.body()).startsWith("\uFEFFSolicitante;Substituto;");
    String[] lines = csv.body().split("\r\n");
    assertThat(lines).hasSize(2);
    assertThat(lines[1]).startsWith(teacherId.value() + ";;").contains(";Consulta médica;");
    String id = json.readTree(created.body()).get("id").asString();
    firestore.document("substitutions/" + id + "/private/details").delete().get();
    HttpResponse<String> withoutDetails =
        call(admin, "GET", "/v1/exports/substitutions.csv" + range, null, null);
    assertThat(withoutDetails.statusCode()).as(withoutDetails.body()).isEqualTo(200);
    assertThat(List.of(withoutDetails.body().split("\r\n")))
        .hasSize(2)
        .last()
        .satisfies(
            line ->
                assertThat(line).startsWith(teacherId.value() + ";;").doesNotContain("Consulta"));

    assertThat(call(teacher, "GET", "/v1/exports/substitutions.csv", null, null).statusCode())
        .isEqualTo(403);
    assertThat(call(teacher, "GET", "/v1/exports/substitutions/summary", null, null).statusCode())
        .isEqualTo(403);
    HttpResponse<String> malformed =
        call(admin, "GET", "/v1/exports/substitutions.csv?include_cancelled=yes", null, null);
    assertThat(malformed.statusCode()).as(malformed.body()).isEqualTo(400);
    assertThat(json.readTree(malformed.body()).get("errors").get(0).get("field").asString())
        .isEqualTo("include_cancelled");
  }

  @Test
  void theAdminReadsTheDashboardAndThePendingLinesOfTheHub() throws Exception {
    HttpResponse<String> created = create(teacher, null);
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);

    HttpResponse<String> month =
        call(admin, "GET", "/v1/dashboard?period=MONTH&date_from=" + date, null, null);

    assertThat(month.statusCode()).as(month.body()).isEqualTo(200);
    JsonNode body = json.readTree(month.body());
    assertThat(body.get("period_start").asString()).isEqualTo(date.withDayOfMonth(1).toString());
    assertThat(body.get("current_count").asLong()).isEqualTo(1);
    assertThat(body.get("total_count").asLong()).isEqualTo(1);
    assertThat(body.get("bucket").asString()).isEqualTo("WEEK");
    assertThat(body.get("requesters").get(0).get("teacher_id").asString())
        .isEqualTo(teacherId.value());
    assertThat(body.get("delta_percent").isNull()).isTrue();
    assertThat(body.get("class_swap_count").asLong()).isZero();
    HttpResponse<String> semester = call(admin, "GET", "/v1/dashboard?period=SEMESTER", null, null);
    assertThat(semester.statusCode()).as(semester.body()).isEqualTo(422);
    assertThat(json.readTree(semester.body()).get("code").asString())
        .isEqualTo("ACADEMIC_TERM_NOT_CONFIGURED");

    HttpResponse<String> pending = call(admin, "GET", "/v1/dashboard/pending", null, null);
    assertThat(pending.statusCode()).as(pending.body()).isEqualTo(200);
    JsonNode lines = json.readTree(pending.body());
    assertThat(lines.get("without_substitute_count").asLong()).isEqualTo(1);
    assertThat(lines.get("overdue_count").asLong()).isZero();
    assertThat(lines.get("review_required_count").asLong()).isZero();
    assertThat(lines.get("next_without_substitute").get("date").asString())
        .isEqualTo(date.toString());

    assertThat(call(teacher, "GET", "/v1/dashboard?period=MONTH", null, null).statusCode())
        .isEqualTo(403);
    assertThat(call(teacher, "GET", "/v1/dashboard/pending", null, null).statusCode())
        .isEqualTo(403);
  }

  @Test
  void onlyTheSchedulersTokenRunsTheJobs() throws Exception {
    assertThat(job(null, "/internal/jobs/tick").statusCode()).isEqualTo(401);
    assertThat(job(teacher, "/internal/jobs/tick").statusCode()).isEqualTo(401);
    assertThat(
            job(
                    SchedulerTokens.valid("someone@project.iam.gserviceaccount.com"),
                    "/internal/jobs/tick")
                .statusCode())
        .isEqualTo(403);

    HttpResponse<String> ran =
        job(SchedulerTokens.valid(SchedulerTokens.INVOKER), "/internal/jobs/daily-reminder");

    assertThat(ran.statusCode()).as(ran.body()).isEqualTo(200);
    JsonNode result = json.readTree(ran.body());
    assertThat(result.has("started_at")).isTrue();
    assertThat(result.has("finished_at")).isTrue();
    assertThat(result.has("reminders_created")).isTrue();
    assertThat(
            call(SchedulerTokens.valid(SchedulerTokens.INVOKER), "GET", "/v1/me", null, null)
                .statusCode())
        .isEqualTo(401);
  }

  @Test
  void theTickCompletesWhatIsOverResumesATaskAndResendsAPush() throws Exception {
    HttpResponse<String> registered =
        call(
            otherTeacher,
            "PUT",
            "/v1/me/devices/phone-2",
            null,
            "{\"fcm_token\":\"token-2\",\"platform\":\"ANDROID\"}");
    assertThat(registered.statusCode()).as(registered.body()).isEqualTo(204);
    String id = createdWithSubstitute(otherTeacherId);
    HttpResponse<String> accepted =
        command(otherTeacher, "/v1/substitutions/" + id + "/accept", "\"1\"", null);
    assertThat(accepted.statusCode()).as(accepted.body()).isEqualTo(200);
    firestore
        .document("substitutions/" + id)
        .update(
            Map.of(
                "substitution_date",
                "2026-01-07",
                "completes_at",
                Timestamp.ofTimeSecondsAndNanos(
                    Instant.parse("2026-01-07T11:20:00Z").getEpochSecond(), 0)))
        .get();
    Notification pending =
        Notification.of(
            otherTeacherId,
            id,
            NotificationType.SUBSTITUTE_ACCEPTED,
            "Título",
            "Mensagem",
            Instant.now().minus(Duration.ofHours(1)),
            ZoneId.of("America/Sao_Paulo"));
    firestore
        .document("notifications/" + pending.id())
        .set(NotificationDocuments.fields(pending))
        .get();
    MaintenanceTask task =
        MaintenanceTask.revalidation(
            List.of(Selector.where(Selector.Field.PARTICIPANT, "nobody")),
            adminId,
            Instant.now().minus(Duration.ofMinutes(5)));
    firestore
        .document("maintenance_tasks/" + task.id())
        .set(MaintenanceTaskDocuments.fields(task))
        .get();

    HttpResponse<String> ran =
        job(SchedulerTokens.valid(SchedulerTokens.INVOKER), "/internal/jobs/tick");

    assertThat(ran.statusCode()).as(ran.body()).isEqualTo(200);
    JsonNode result = json.readTree(ran.body());
    assertThat(result.get("completed_substitutions").asLong()).isEqualTo(1);
    assertThat(result.get("maintenance_tasks_done").asLong()).isEqualTo(1);
    assertThat(result.get("notifications_sent").asLong()).isEqualTo(1);
    DocumentSnapshot completed = firestore.document("substitutions/" + id).get().get();
    assertThat(completed.getString("status")).isEqualTo("COMPLETED");
    assertThat(completed.getLong("version")).isEqualTo(3);
    assertThat(
            firestore
                .collection("substitutions/" + id + "/events")
                .whereEqualTo("event_type", "COMPLETED")
                .get()
                .get()
                .getDocuments())
        .singleElement()
        .satisfies(event -> assertThat(event.getString("user_id")).isNull());
    DocumentSnapshot done = firestore.document("maintenance_tasks/" + task.id()).get().get();
    assertThat(done.getString("status")).isEqualTo("DONE");
    assertThat(done.getTimestamp("expires_at")).isNotNull();
    assertThat(
            firestore
                .document("notifications/" + pending.id())
                .get()
                .get()
                .get("delivery.push_status"))
        .isEqualTo("SENT");
  }

  @Test
  void theReminderOfADayIsWrittenOnceForTheRequesterAndTheSubstitute() throws Exception {
    String id = createdWithSubstitute(otherTeacherId);
    HttpResponse<String> accepted =
        command(otherTeacher, "/v1/substitutions/" + id + "/accept", "\"1\"", null);
    assertThat(accepted.statusCode()).as(accepted.body()).isEqualTo(200);

    assertThat(reminders.send(date)).isEqualTo(new SendDailyReminders.Sent(2, true));
    assertThat(reminders.send(date).created()).isZero();

    assertThat(
            firestore
                .collection("notifications")
                .whereEqualTo("type", "DAILY_REMINDER")
                .get()
                .get()
                .getDocuments())
        .extracting(DocumentSnapshot::getId)
        .containsExactlyInAnyOrder(
            Notification.reminderId(id, date, teacherId),
            Notification.reminderId(id, date, otherTeacherId));
  }

  @Test
  void theReminderFindsAConfirmedSwapOnBothOfItsDays() throws Exception {
    Swap swap = otherTeachesMathematicsInTheClass();
    SubstitutionId id = new SubstitutionId(confirmedSwap(swap));

    assertThat(store.findConfirmedOn(date)).contains(id);
    assertThat(store.findConfirmedOn(swap.date())).contains(id);
  }

  private HttpResponse<String> job(String token, String path) throws Exception {
    HttpRequest.Builder request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
            .POST(HttpRequest.BodyPublishers.noBody());
    if (token != null) {
      request.header("Authorization", "Bearer " + token);
    }
    return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
  }

  private JsonNode history(String query) throws Exception {
    HttpResponse<String> response = call(teacher, "GET", "/v1/substitutions" + query, null, null);
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    return json.readTree(response.body());
  }

  private static List<String> ids(JsonNode page) {
    return page.get("items").valueStream().map(item -> item.get("id").asString()).toList();
  }

  private String confirmedSwap(Swap swap) throws Exception {
    String id = json.readTree(createSwap(swap).body()).get("id").asString();
    HttpResponse<String> accepted =
        command(otherTeacher, "/v1/substitutions/" + id + "/accept", "\"1\"", null);
    assertThat(accepted.statusCode()).as(accepted.body()).isEqualTo(200);
    return id;
  }

  private HttpResponse<String> giveAwayTheReceivedLesson(Swap swap) throws Exception {
    return call(
        otherTeacher,
        "POST",
        "/v1/substitutions",
        null,
        "{\"subject_offering_id\":\""
            + swap.offeringId()
            + "\",\"substitution_date\":\""
            + date
            + "\",\"time_slot_ids\":[\""
            + slotId
            + "\"],\"justification\":\"Banca\",\"substitution_type\":\"ACTIVITY_APPLICATION\",\"has_activity_declaration\":true}");
  }

  private HttpResponse<String> cancelSwap(String id) throws Exception {
    return command(
        teacher,
        "/v1/substitutions/" + id + "/cancel",
        "\"2\"",
        "{\"cancellation_reason\":\"Mudou a agenda\"}");
  }

  private record Swap(String offeringId, String slotId, LocalDate date, String lessonId) {}

  private Swap otherTeachesMathematicsInTheClass() throws Exception {
    String subject = created("/v1/subjects", "{\"name\":\"Matemática\"}");
    String offering =
        created(
            "/v1/subject-offerings",
            "{\"class_id\":\"" + classId + "\",\"subject_id\":\"" + subject + "\"}");
    String slot =
        created(
            "/v1/time-slots",
            "{\"name\":\"2º período\",\"shift\":\"MORNING\",\"start_time\":\"08:20\",\"end_time\":\"09:10\",\"order\":2}");
    HttpResponse<String> lesson =
        call(
            admin,
            "POST",
            "/v1/teaching-schedules",
            null,
            "{\"teacher_id\":\""
                + otherTeacherId.value()
                + "\",\"subject_offering_id\":\""
                + offering
                + "\",\"time_slot_id\":\""
                + slot
                + "\",\"weekday\":\""
                + date.getDayOfWeek()
                + "\"}");
    assertThat(lesson.statusCode()).as(lesson.body()).isEqualTo(201);
    return new Swap(
        offering,
        slot,
        date.plusWeeks(1),
        json.readTree(lesson.body()).get("teaching_schedule").get("id").asString());
  }

  private HttpResponse<String> createSwap(Swap swap) throws Exception {
    return call(
        teacher,
        "POST",
        "/v1/substitutions",
        null,
        "{\"subject_offering_id\":\""
            + offeringId
            + "\",\"substitution_date\":\""
            + date
            + "\",\"time_slot_ids\":[\""
            + slotId
            + "\"],\"justification\":\"Congresso\",\"substitution_type\":\"CLASS_SWAP\",\"class_swap\":{\"swap_teacher_id\":\""
            + otherTeacherId.value()
            + "\",\"swap_subject_offering_id\":\""
            + swap.offeringId()
            + "\",\"swap_date\":\""
            + swap.date()
            + "\",\"swap_time_slot_ids\":[\""
            + swap.slotId()
            + "\"]}}");
  }

  @SuppressWarnings("unchecked")
  private List<Map<String, Object>> entries(String lockId, LocalDate day) throws Exception {
    DocumentSnapshot lock = firestore.document("schedule_locks/" + lockId + "_" + day).get().get();
    return lock.exists() ? (List<Map<String, Object>>) lock.get("entries") : List.of();
  }

  private String createdWithSubstitute(UserId substitute) throws Exception {
    return createdWithSubstitute(date, substitute);
  }

  private String createdWithSubstitute(LocalDate day, UserId substitute) throws Exception {
    HttpResponse<String> created = createWith(teacher, offeringId, day, substitute);
    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    return json.readTree(created.body()).get("id").asString();
  }

  private List<Map<String, Object>> entries(String lockId) throws Exception {
    return entries(lockId, date);
  }

  private String lessonBody(UserId teacher, String offering) {
    return "{\"teacher_id\":\""
        + teacher.value()
        + "\",\"subject_offering_id\":\""
        + offering
        + "\",\"time_slot_id\":\""
        + slotId
        + "\",\"weekday\":\""
        + date.getDayOfWeek()
        + "\"}";
  }

  private HttpResponse<String> createWith(
      String token, String offering, LocalDate day, UserId substitute) throws Exception {
    return call(
        token,
        "POST",
        "/v1/substitutions",
        null,
        "{\"subject_offering_id\":\""
            + offering
            + "\",\"substitution_date\":\""
            + day
            + "\",\"time_slot_ids\":[\""
            + slotId
            + "\"],\"justification\":\"x\",\"substitution_type\":\"ACTIVITY_APPLICATION\",\"has_activity_declaration\":true,\"substitute_teacher_id\":\""
            + substitute.value()
            + "\"}");
  }

  private HttpResponse<String> create(String token, String key) throws Exception {
    return call(
        token,
        "POST",
        "/v1/substitutions",
        key,
        "{\"subject_offering_id\":\""
            + offeringId
            + "\",\"substitution_date\":\""
            + date
            + "\",\"time_slot_ids\":[\""
            + slotId
            + "\"],\"justification\":\"Consulta médica\",\"substitution_type\":\"ACTIVITY_APPLICATION\",\"has_activity_declaration\":true}");
  }

  private static LocalDate nextWeekday(LocalDate day) {
    while (day.getDayOfWeek() == DayOfWeek.SATURDAY || day.getDayOfWeek() == DayOfWeek.SUNDAY) {
      day = day.plusDays(1);
    }
    return day;
  }

  private String created(String path, String body) throws Exception {
    HttpResponse<String> response = call(admin, "POST", path, null, body);
    assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
    return json.readTree(response.body()).get("id").asString();
  }

  private UserId seedUser(Role role, String prefix) {
    String id = prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
    UserId userId = new UserId(id);
    Instant now = Instant.now();
    users.inTransaction(
        tx -> {
          tx.saveUser(
              User.create(userId, id, email(id + "@school.example"), role, true, null, now));
          tx.createAuthorization(id + "@school.example", userId, now);
          if (role == Role.ADMIN) {
            tx.saveActiveAdminCount(1);
          }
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

  private HttpResponse<String> call(
      String token, String method, String path, String key, String body) throws Exception {
    HttpRequest.Builder request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
            .header("Authorization", "Bearer " + token)
            .method(
                method,
                body == null
                    ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(body));
    if (body != null) {
      request.header("Content-Type", "application/json");
    }
    if (key != null) {
      request.header("Idempotency-Key", key);
    }
    return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
  }
}
