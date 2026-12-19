package com.arturferreto.subdoc.substitution;

import static com.arturferreto.subdoc.identity.domain.Emails.email;
import static org.assertj.core.api.Assertions.assertThat;

import com.arturferreto.subdoc.identity.application.port.IdentityStore;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.User;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.support.FirebaseEmulators;
import com.arturferreto.subdoc.support.FirebaseEmulators.Session;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.DayOfWeek;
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
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(
    webEnvironment = WebEnvironment.RANDOM_PORT,
    properties = "app.volunteer-broadcast.enabled=true")
class LeavesEmulatorIT {

  private final FirebaseEmulators emulators = new FirebaseEmulators();
  private final HttpClient http = HttpClient.newHttpClient();

  @LocalServerPort private int port;
  @Autowired private IdentityStore users;
  @Autowired private Firestore firestore;
  @Autowired private JsonMapper json;

  private String admin;
  private UserId adminId;
  private String teacher;
  private UserId teacherId;
  private String other;
  private UserId otherId;
  private String courseId;
  private String offeringId;
  private String first;
  private String second;

  private final LocalDate day = nextWeekday(LocalDate.now(ZoneId.of("America/Sao_Paulo")));

  private final LocalDate nextWeek = day.plusDays(7);

  @BeforeEach
  void seed() throws Exception {
    emulators.clearFirestore();
    adminId = seedUser(Role.ADMIN, "adm");
    admin = signedIn(adminId);
    teacherId = seedUser(Role.TEACHER, "tea");
    teacher = signedIn(teacherId);
    otherId = seedUser(Role.TEACHER, "oth");
    other = signedIn(otherId);
    courseId = created("/v1/courses", "{\"name\":\"Informática\",\"acronym\":\"INF\"}");
    String classId =
        created(
            "/v1/classes",
            "{\"course_id\":\"" + courseId + "\",\"name\":\"1º Ano\",\"year\":2026}");
    String subjectId = created("/v1/subjects", "{\"name\":\"Física\"}");
    offeringId =
        created(
            "/v1/subject-offerings",
            "{\"class_id\":\"" + classId + "\",\"subject_id\":\"" + subjectId + "\"}");
    first = slot("1º período", "07:30", "08:20", 1);
    second = slot("2º período", "08:20", "09:10", 2);
    teaches(teacherId, offeringId, first);
    teaches(teacherId, offeringId, second);
  }

  @Test
  void theLessonsAreCreatedDateByDateWithTheirLocksAndOneNoticePerPerson() throws Exception {
    HttpResponse<String> response =
        leave(
            teacher,
            UUID.randomUUID().toString(),
            lesson(day, first, otherId),
            lesson(day, second, otherId),
            lesson(nextWeek, first, otherId),
            lesson(nextWeek, second, null));

    assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
    JsonNode body = json.readTree(response.body());
    String leaveId = body.get("leave").get("id").asString();
    List<String> ids = new ArrayList<>();
    for (JsonNode result : body.get("results")) {
      assertThat(result.get("outcome").asString()).isEqualTo("DONE");
      assertThat(result.get("dropped").isNull()).isTrue();
      assertThat(result.get("substitution").get("leave").get("id").asString()).isEqualTo(leaveId);
      ids.add(result.get("substitution_id").asString());
    }
    for (String id : ids) {
      Map<String, Object> leave = leaveOf(id);
      assertThat(leave)
          .containsEntry("id", leaveId)
          .containsEntry("start_date", day.toString())
          .containsEntry("end_date", nextWeek.toString());
    }
    assertThat(entries("teacher_" + teacherId.value() + "_" + day)).hasSize(2);
    assertThat(entries("teacher_" + teacherId.value() + "_" + nextWeek)).hasSize(2);
    assertThat(entries("teacher_" + otherId.value() + "_" + day)).hasSize(2);
    List<QueryDocumentSnapshot> notices = notices();
    assertThat(notices)
        .extracting(
            n -> n.getString("user_id"), n -> n.getString("type"), n -> n.getString("leave_id"))
        .containsExactlyInAnyOrder(
            org.assertj.core.groups.Tuple.tuple(otherId.value(), "SUBSTITUTE_REQUESTED", leaveId),
            org.assertj.core.groups.Tuple.tuple(
                adminId.value(), "ADMIN_PENDING_SUBSTITUTE", leaveId));
    assertThat(notices)
        .filteredOn(n -> n.getString("user_id").equals(otherId.value()))
        .extracting(n -> n.getString("title"))
        .containsExactly("Indicação para substituir 3 aulas");
  }

  @Test
  void whoIsFreeForTheLessonsOfAnAbsenceWithoutSubstituteGetsOneNotice() throws Exception {
    HttpResponse<String> registered =
        call(
            other,
            "PUT",
            "/v1/me/devices/phone-new",
            null,
            "{\"fcm_token\":\"t-new\",\"platform\":\"ANDROID\",\"app_version\":\"1.1.0\"}");
    assertThat(registered.statusCode()).as(registered.body()).isEqualTo(204);

    HttpResponse<String> response =
        leave(
            teacher,
            UUID.randomUUID().toString(),
            lesson(nextWeek, first, null),
            lesson(nextWeek, second, null));

    assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
    JsonNode body = json.readTree(response.body());
    String leaveId = body.get("leave").get("id").asString();
    List<String> ids = new ArrayList<>();
    body.get("results").forEach(result -> ids.add(result.get("substitution_id").asString()));
    assertThat(notices())
        .filteredOn(n -> "SUBSTITUTE_NEEDED".equals(n.getString("type")))
        .singleElement()
        .satisfies(
            n -> {
              assertThat(n.getString("user_id")).isEqualTo(otherId.value());
              assertThat(n.getString("leave_id")).isEqualTo(leaveId);
              assertThat(ids).contains(n.getString("substitution_id"));
              assertThat(n.getString("title"))
                  .isEqualTo("2 aulas sem substituto em que você está livre");
            });
    assertThat(firestore.collection("substitute_needed_tasks").get().get().isEmpty()).isTrue();
  }

  @Test
  void theSameKeyTwiceAtOnceCreatesEachLessonOnceAndNotifiesOnce() throws Exception {
    String key = UUID.randomUUID().toString();
    CountDownLatch start = new CountDownLatch(1);
    List<Future<HttpResponse<String>>> responses = new ArrayList<>();
    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
      for (int i = 0; i < 2; i++) {
        responses.add(
            executor.submit(
                () -> {
                  start.await();
                  return leave(
                      teacher,
                      key,
                      lesson(day, first, otherId),
                      lesson(day, second, otherId),
                      lesson(nextWeek, first, otherId),
                      lesson(nextWeek, second, otherId));
                }));
      }
      start.countDown();
    }

    List<List<String>> ids = new ArrayList<>();
    for (Future<HttpResponse<String>> response : responses) {
      assertThat(response.get().statusCode()).as(response.get().body()).isEqualTo(201);
      List<String> created = new ArrayList<>();
      json.readTree(response.get().body())
          .get("results")
          .forEach(r -> created.add(r.get("substitution_id").asString()));
      ids.add(created);
    }
    assertThat(ids.get(0)).isEqualTo(ids.get(1)).doesNotContainNull();
    assertThat(firestore.collection("substitutions").get().get().size()).isEqualTo(4);
    assertThat(notices())
        .filteredOn(n -> n.getString("user_id").equals(otherId.value()))
        .hasSize(1);
  }

  @Test
  void aSubstituteWhoTeachesThenIsDroppedInTheLessonsTransaction() throws Exception {
    String otherClass =
        created(
            "/v1/classes",
            "{\"course_id\":\"" + courseId + "\",\"name\":\"2º Ano\",\"year\":2026}");
    String otherSubject = created("/v1/subjects", "{\"name\":\"Química\"}");
    String otherOffering =
        created(
            "/v1/subject-offerings",
            "{\"class_id\":\"" + otherClass + "\",\"subject_id\":\"" + otherSubject + "\"}");
    teaches(otherId, otherOffering, first);

    HttpResponse<String> response =
        leave(
            teacher,
            UUID.randomUUID().toString(),
            lesson(day, first, otherId),
            lesson(day, second, otherId));

    assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
    JsonNode results = json.readTree(response.body()).get("results");
    JsonNode dropped = results.get(0);
    assertThat(dropped.get("outcome").asString()).isEqualTo("DONE");
    assertThat(dropped.get("dropped").asString()).isEqualTo("SUBSTITUTE");
    assertThat(dropped.get("dropped_teacher_id").asString()).isEqualTo(otherId.value());
    assertThat(dropped.get("problem").get("code").asString()).isEqualTo("SCHEDULE_CONFLICT");
    assertThat(dropped.get("problem").get("conflicts").get(0).get("code").asString())
        .isEqualTo("SUBSTITUTE_REGULAR_CLASS_CONFLICT");
    assertThat(dropped.get("substitution").get("status").asString())
        .isEqualTo("PENDING_SUBSTITUTE");
    assertThat(results.get(1).get("substitution").get("status").asString())
        .isEqualTo("WAITING_CONFIRMATION");
    assertThat(notices())
        .filteredOn(n -> n.getString("user_id").equals(otherId.value()))
        .extracting(n -> n.getString("title"))
        .containsExactly("Indicação para substituir 1 aula");
  }

  @Test
  void theSubstituteAcceptsInBulkAndTheRequesterCancelsAndJustifiesTheRest() throws Exception {
    JsonNode body =
        json.readTree(
            leave(
                    teacher,
                    UUID.randomUUID().toString(),
                    lesson(day, first, otherId),
                    lesson(day, second, otherId),
                    lesson(nextWeek, first, null))
                .body());
    String leaveId = body.get("leave").get("id").asString();
    String a = body.get("results").get(0).get("substitution_id").asString();
    String b = body.get("results").get(1).get("substitution_id").asString();

    HttpResponse<String> accepted =
        call(
            other,
            "POST",
            "/v1/leaves/" + leaveId + "/accept",
            null,
            "{\"items\":[{\"substitution_id\":\""
                + a
                + "\",\"version\":1},{\"substitution_id\":\""
                + b
                + "\",\"version\":1}]}");
    assertThat(accepted.statusCode()).as(accepted.body()).isEqualTo(200);
    assertThat(json.readTree(accepted.body()).get("results"))
        .extracting(
            r -> r.get("outcome").asString(), r -> r.get("substitution").get("status").asString())
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple("DONE", "CONFIRMED"),
            org.assertj.core.groups.Tuple.tuple("DONE", "CONFIRMED"));
    assertThat(notices())
        .filteredOn(n -> n.getString("user_id").equals(teacherId.value()))
        .extracting(
            n -> n.getString("type"), n -> n.getString("title"), n -> n.getString("leave_id"))
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple(
                "SUBSTITUTE_ACCEPTED", otherId.value() + " aceitou 2 aulas", leaveId));

    HttpResponse<String> justified =
        call(
            teacher,
            "PUT",
            "/v1/leaves/" + leaveId + "/justification",
            null,
            "{\"justification\":\"Congresso nacional\",\"has_activity_declaration\":true}");
    assertThat(justified.statusCode()).as(justified.body()).isEqualTo(200);
    assertThat(
            call(
                    admin,
                    "PUT",
                    "/v1/leaves/" + leaveId + "/justification",
                    null,
                    "{\"justification\":\"x\",\"has_activity_declaration\":true}")
                .statusCode())
        .isEqualTo(403);

    HttpResponse<String> cancelled =
        call(
            teacher,
            "POST",
            "/v1/leaves/" + leaveId + "/cancel",
            null,
            "{\"cancellation_reason\":\"Voltei antes\"}");
    assertThat(cancelled.statusCode()).as(cancelled.body()).isEqualTo(200);
    assertThat(json.readTree(cancelled.body()).get("results"))
        .extracting(r -> r.get("outcome").asString())
        .containsExactly("DONE", "DONE", "DONE");
    assertThat(notices())
        .filteredOn(n -> "SUBSTITUTION_CANCELLED".equals(n.getString("type")))
        .extracting(n -> n.getString("user_id"))
        .containsExactlyInAnyOrder(otherId.value(), adminId.value());
    DocumentSnapshot details =
        firestore.document("substitutions/" + a + "/private/details").get().get();
    assertThat(details.getString("justification")).isEqualTo("Congresso nacional");
    assertThat(
            call(
                    other,
                    "POST",
                    "/v1/leaves/missing/cancel",
                    null,
                    "{\"cancellation_reason\":\"x\"}")
                .statusCode())
        .isEqualTo(404);
  }

  @Test
  void aRepetitionOfTheSameBulkAcceptStaysQuiet() throws Exception {
    JsonNode body =
        json.readTree(
            leave(
                    teacher,
                    UUID.randomUUID().toString(),
                    lesson(day, first, otherId),
                    lesson(day, second, otherId))
                .body());
    String leaveId = body.get("leave").get("id").asString();
    String a = body.get("results").get(0).get("substitution_id").asString();
    String b = body.get("results").get(1).get("substitution_id").asString();
    String request =
        "{\"items\":[{\"substitution_id\":\""
            + a
            + "\",\"version\":1},{\"substitution_id\":\""
            + b
            + "\",\"version\":1}]}";

    assertThat(call(other, "POST", "/v1/leaves/" + leaveId + "/accept", null, request).statusCode())
        .isEqualTo(200);
    assertThat(call(other, "POST", "/v1/leaves/" + leaveId + "/accept", null, request).statusCode())
        .isEqualTo(200);

    assertThat(notices())
        .filteredOn(
            n ->
                n.getString("user_id").equals(teacherId.value())
                    && "SUBSTITUTE_ACCEPTED".equals(n.getString("type")))
        .hasSize(1);
  }

  @Test
  void theHistoryBringsTheAbsenceTogetherAndFiltersByIt() throws Exception {
    JsonNode body =
        json.readTree(
            leave(
                    teacher,
                    UUID.randomUUID().toString(),
                    lesson(day, first, null),
                    lesson(nextWeek, first, null))
                .body());
    String leaveId = body.get("leave").get("id").asString();
    HttpResponse<String> single =
        call(
            teacher,
            "POST",
            "/v1/substitutions",
            null,
            "{\"subject_offering_id\":\""
                + offeringId
                + "\",\"substitution_date\":\""
                + day
                + "\",\"time_slot_ids\":[\""
                + second
                + "\"],\"justification\":\"x\",\"substitution_type\":\"ACTIVITY_APPLICATION\",\"has_activity_declaration\":true}");
    assertThat(single.statusCode()).as(single.body()).isEqualTo(201);

    assertThat(history("").get("items"))
        .extracting(item -> item.get("leave").isNull())
        .containsExactly(false, true, false);
    JsonNode grouped = history("group_leaves=true");
    assertThat(grouped.get("items"))
        .extracting(item -> item.get("leave").isNull())
        .containsExactly(false, false, true);
    assertThat(grouped.get("items").get(0).get("leave").get("lesson_count").asInt()).isEqualTo(2);
    assertThat(
            grouped
                .get("items")
                .get(0)
                .get("leave")
                .get("status_counts")
                .get("pending_substitute")
                .asInt())
        .isEqualTo(2);
    JsonNode filtered = history("leave_id=" + leaveId);
    assertThat(filtered.get("items")).hasSize(2);
    JsonNode plain = history("");
    assertThat(plain.get("items").get(0).get("leave").has("lesson_count")).isFalse();
  }

  @Test
  void theOccurrencesMarkWhatIsAskedForAndListTheCommitments() throws Exception {
    HttpResponse<String> asked =
        call(
            teacher,
            "POST",
            "/v1/substitutions",
            null,
            "{\"subject_offering_id\":\""
                + offeringId
                + "\",\"substitution_date\":\""
                + day
                + "\",\"time_slot_ids\":[\""
                + first
                + "\"],\"justification\":\"x\",\"substitution_type\":\"ACTIVITY_APPLICATION\",\"has_activity_declaration\":true,\"substitute_teacher_id\":\""
                + otherId.value()
                + "\"}");
    assertThat(asked.statusCode()).as(asked.body()).isEqualTo(201);
    String id = json.readTree(asked.body()).get("id").asString();
    String range = "date_from=" + day + "&date_to=" + day.plusDays(29);

    JsonNode occurrences =
        json.readTree(
            call(
                    teacher,
                    "GET",
                    "/v1/teachers/" + teacherId.value() + "/schedule-occurrences?" + range,
                    null,
                    null)
                .body());
    assertThat(occurrences.get("items").get(0).get("open_substitution_id").asString())
        .isEqualTo(id);
    assertThat(occurrences.has("substitute_commitments")).isFalse();
    HttpResponse<String> theirs =
        call(
            other,
            "GET",
            "/v1/teachers/"
                + otherId.value()
                + "/schedule-occurrences?"
                + range
                + "&substitute_commitments=true",
            null,
            null);
    JsonNode commitment = json.readTree(theirs.body()).get("substitute_commitments").get(0);
    assertThat(commitment.get("substitution_id").asString()).isEqualTo(id);
    assertThat(commitment.get("side").asString()).isEqualTo("MAIN");
    assertThat(commitment.get("status").asString()).isEqualTo("WAITING_CONFIRMATION");
    assertThat(commitment.has("justification")).isFalse();
    HttpResponse<String> notMine =
        call(
            teacher,
            "GET",
            "/v1/teachers/"
                + otherId.value()
                + "/schedule-occurrences?"
                + range
                + "&substitute_commitments=true",
            null,
            null);
    assertThat(notMine.statusCode()).isEqualTo(403);
    assertThat(
            call(
                    teacher,
                    "GET",
                    "/v1/teachers/"
                        + teacherId.value()
                        + "/schedule-occurrences?date_from="
                        + day
                        + "&date_to="
                        + day.plusDays(30),
                    null,
                    null)
                .statusCode())
        .isEqualTo(400);
  }

  private String lesson(LocalDate date, String slot, UserId substitute) {
    return "{\"subject_offering_id\":\""
        + offeringId
        + "\",\"substitution_date\":\""
        + date
        + "\",\"time_slot_ids\":[\""
        + slot
        + "\"],\"substitution_type\":\"ACTIVITY_APPLICATION\",\"substitute_teacher_id\":"
        + (substitute == null ? "null" : "\"" + substitute.value() + "\"")
        + "}";
  }

  private HttpResponse<String> leave(String token, String key, String... lessons) throws Exception {
    return call(
        token,
        "POST",
        "/v1/leaves",
        key,
        "{\"start_date\":\""
            + day
            + "\",\"end_date\":\""
            + nextWeek
            + "\",\"justification\":\"Congresso de ensino\",\"has_activity_declaration\":true,\"lessons\":["
            + String.join(",", lessons)
            + "]}");
  }

  private JsonNode history(String query) throws Exception {
    HttpResponse<String> response = call(admin, "GET", "/v1/substitutions?" + query, null, null);
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    return json.readTree(response.body());
  }

  @SuppressWarnings("unchecked")
  private Map<String, Object> leaveOf(String id) throws Exception {
    DocumentSnapshot doc = firestore.document("substitutions/" + id).get().get();
    return (Map<String, Object>) doc.get("leave");
  }

  @SuppressWarnings("unchecked")
  private List<Map<String, Object>> entries(String lockId) throws Exception {
    DocumentSnapshot lock = firestore.document("schedule_locks/" + lockId).get().get();
    return lock.exists() ? (List<Map<String, Object>>) lock.get("entries") : List.of();
  }

  private List<QueryDocumentSnapshot> notices() throws Exception {
    return firestore.collection("notifications").get().get().getDocuments();
  }

  private String slot(String name, String start, String end, int order) throws Exception {
    return created(
        "/v1/time-slots",
        "{\"name\":\""
            + name
            + "\",\"shift\":\"MORNING\",\"start_time\":\""
            + start
            + "\",\"end_time\":\""
            + end
            + "\",\"order\":"
            + order
            + "}");
  }

  private void teaches(UserId who, String offering, String slot) throws Exception {
    HttpResponse<String> lesson =
        call(
            admin,
            "POST",
            "/v1/teaching-schedules",
            null,
            "{\"teacher_id\":\""
                + who.value()
                + "\",\"subject_offering_id\":\""
                + offering
                + "\",\"time_slot_id\":\""
                + slot
                + "\",\"weekday\":\""
                + day.getDayOfWeek()
                + "\"}");
    assertThat(lesson.statusCode()).as(lesson.body()).isEqualTo(201);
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
