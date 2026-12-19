package com.arturferreto.subdoc.achievement;

import static com.arturferreto.subdoc.identity.domain.Emails.email;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CHEMISTRY_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M1;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.inStatus;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.pending;
import static org.assertj.core.api.Assertions.assertThat;

import com.arturferreto.subdoc.identity.application.port.IdentityStore;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.User;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.platform.security.SchedulerTokenVerifier;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore;
import com.arturferreto.subdoc.substitution.domain.Person;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionEvent;
import com.arturferreto.subdoc.substitution.domain.SubstitutionEventType;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import com.arturferreto.subdoc.support.FirebaseEmulators;
import com.arturferreto.subdoc.support.FirebaseEmulators.Session;
import com.arturferreto.subdoc.support.SchedulerTokens;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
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

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class AchievementsEmulatorIT {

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
  @Autowired private SubstitutionStore store;

  private UserId requesterId;
  private UserId substituteId;
  private String substitute;
  private String other;

  private static final LocalDate THURSDAY = LocalDate.parse("2026-10-15");

  @BeforeEach
  void seed() throws Exception {
    emulators.clearFirestore();
    requesterId = seedUser("req");
    substituteId = seedUser("sub");
    substitute = signedIn(substituteId);
    other = signedIn(seedUser("oth"));
  }

  @Test
  void theFirstTickUnlocksTheHistorySilentlyAndTheUserReadsAndCelebratesOnlyTheirOwn()
      throws Exception {
    String id = confirmedOnThursday();

    JsonNode ran = tick();

    assertThat(ran.get("completed_substitutions").asLong()).isEqualTo(1);
    assertThat(ran.get("achievements_evaluated").asLong()).isEqualTo(3);
    assertThat(ran.get("achievements_unlocked").asLong()).isEqualTo(1);
    assertThat(firestore.document("achievement_releases/v1").get().get().exists()).isTrue();
    assertThat(notificationsOf(substituteId)).isEmpty();
    DocumentSnapshot doc = firestore.document("achievements/" + substituteId.value()).get().get();
    assertThat(doc.getBoolean("stale")).isFalse();
    assertThat(doc.getBoolean("backfill")).isFalse();

    JsonNode mine = get(substitute);
    assertThat(mine.get("total_periods").asInt()).isEqualTo(1);
    assertThat(mine.get("level").isNull()).isTrue();
    assertThat(mine.get("levels")).hasSize(4);
    assertThat(mine.get("levels").get(0).get("min_periods").asInt()).isEqualTo(5);
    assertThat(mine.get("achievements")).hasSize(14);
    JsonNode first = item(mine, "FIRST_SUBSTITUTION");
    assertThat(first.get("unlocked_at").isNull()).isFalse();
    assertThat(first.get("from_history").asBoolean()).isTrue();
    assertThat(first.get("celebrated").asBoolean()).isFalse();
    assertThat(first.get("progress").isNull()).isTrue();
    JsonNode lesson = first.get("unlocked_by");
    assertThat(lesson.get("substitution_id").asString()).isEqualTo(id);
    assertThat(lesson.get("date").asString()).isEqualTo(THURSDAY.toString());
    assertThat(lesson.get("start_time").asString()).isEqualTo("08:20");
    assertThat(lesson.get("end_time").asString()).isEqualTo("09:10");
    assertThat(lesson.get("subject_name").asString()).isEqualTo("Química");
    assertThat(lesson.get("class_name").asString()).isEqualTo("2º Ano");
    assertThat(lesson.has("requester_name")).isFalse();
    JsonNode shifts = item(mine, "ALL_SHIFTS");
    assertThat(shifts.get("progress").get("current").asInt()).isEqualTo(1);
    assertThat(shifts.get("progress").get("target").asInt()).isEqualTo(3);
    assertThat(shifts.get("shifts_done").get(0).asString()).isEqualTo("MORNING");
    assertThat(item(mine, "LEVEL_BRONZE").get("unlocked_by").isNull()).isTrue();

    HttpResponse<String> shown =
        call(
            substitute,
            "POST",
            "/v1/me/achievements/celebrated",
            "{\"codes\":[\"FIRST_SUBSTITUTION\"]}");
    assertThat(shown.statusCode()).as(shown.body()).isEqualTo(204);
    assertThat(item(get(substitute), "FIRST_SUBSTITUTION").get("celebrated").asBoolean()).isTrue();
    HttpResponse<String> wrong =
        call(substitute, "POST", "/v1/me/achievements/celebrated", "{\"codes\":[\"RANKING\"]}");
    assertThat(wrong.statusCode()).as(wrong.body()).isEqualTo(400);
    assertThat(json.readTree(wrong.body()).get("errors").get(0).get("field").asString())
        .isEqualTo("codes[0]");

    JsonNode theirs = get(other);
    assertThat(theirs.get("total_periods").asInt()).isZero();
    assertThat(theirs.get("achievements"))
        .allSatisfy(each -> assertThat(each.get("unlocked_at").isNull()).isTrue());
  }

  @Test
  void afterTheReleaseACompletionWritesOneNotificationWithTheAchievementOnce() throws Exception {
    tick();
    String id = confirmedOnThursday();

    JsonNode ran = tick();

    assertThat(ran.get("achievements_unlocked").asLong()).isEqualTo(1);
    List<QueryDocumentSnapshot> notified = notificationsOf(substituteId);
    assertThat(notified).hasSize(1);
    QueryDocumentSnapshot notice = notified.getFirst();
    assertThat(notice.getString("type")).isEqualTo("ACHIEVEMENT_UNLOCKED");
    assertThat(notice.getString("achievement_code")).isEqualTo("FIRST_SUBSTITUTION");
    assertThat(notice.getString("substitution_id")).isEqualTo(id);
    assertThat(notice.getString("title")).isEqualTo("Nova conquista: Primeira substituição");
    assertThat(notificationsOf(requesterId)).isEmpty();
    assertThat(item(get(substitute), "FIRST_SUBSTITUTION").get("from_history").asBoolean())
        .isFalse();

    tick();
    assertThat(notificationsOf(substituteId)).hasSize(1);
  }

  @Test
  void theAcceptanceOnesReadTheEventsAsFirestoreKeepsThem() throws Exception {
    String id = confirmedOnThursday();
    store.inTransaction(
        tx -> {
          tx.add(
              new SubstitutionEvent(
                  new SubstitutionId(id),
                  requesterId,
                  null,
                  SubstitutionEventType.SUBSTITUTE_CHANGED,
                  "Substitute changed",
                  Map.of(
                      "from_status", "PENDING_SUBSTITUTE",
                      "to_status", "WAITING_CONFIRMATION",
                      "substitute_id", substituteId.value()),
                  Instant.parse("2026-10-15T10:00:00Z")));
          tx.add(
              new SubstitutionEvent(
                  new SubstitutionId(id),
                  substituteId,
                  null,
                  SubstitutionEventType.SUBSTITUTE_ACCEPTED,
                  "Substitute accepted",
                  Map.of("from_status", "WAITING_CONFIRMATION", "to_status", "CONFIRMED"),
                  Instant.parse("2026-10-15T10:20:00Z")));
          return null;
        });

    tick();

    JsonNode mine = get(substitute);
    for (String code : List.of("LIFESAVER", "LAST_MINUTE", "QUICK_RESPONSE")) {
      assertThat(item(mine, code).get("unlocked_at").isNull()).as(code).isFalse();
    }
  }

  private String confirmedOnThursday() {
    String id = "it-" + UUID.randomUUID().toString().substring(0, 8);
    Substitution confirmed =
        inStatus(
            pending(id, new Person(requesterId, "Req"), CHEMISTRY_2, THURSDAY, M1),
            SubstitutionStatus.CONFIRMED,
            new Person(substituteId, "Sub"));
    store.inTransaction(
        tx -> {
          tx.save(confirmed);
          return null;
        });
    return id;
  }

  private JsonNode tick() throws Exception {
    HttpResponse<String> ran =
        http.send(
            HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/internal/jobs/tick"))
                .header("Authorization", "Bearer " + SchedulerTokens.valid(SchedulerTokens.INVOKER))
                .POST(HttpRequest.BodyPublishers.noBody())
                .build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(ran.statusCode()).as(ran.body()).isEqualTo(200);
    return json.readTree(ran.body());
  }

  private JsonNode get(String token) throws Exception {
    HttpResponse<String> response = call(token, "GET", "/v1/me/achievements", null);
    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    return json.readTree(response.body());
  }

  private static JsonNode item(JsonNode achievements, String code) {
    for (JsonNode each : achievements.get("achievements")) {
      if (each.get("code").asString().equals(code)) {
        return each;
      }
    }
    throw new AssertionError("No " + code);
  }

  private List<QueryDocumentSnapshot> notificationsOf(UserId user) throws Exception {
    return firestore
        .collection("notifications")
        .whereEqualTo("user_id", user.value())
        .whereIn("type", List.of("ACHIEVEMENT_UNLOCKED", "LEVEL_UP"))
        .get()
        .get()
        .getDocuments();
  }

  private UserId seedUser(String prefix) {
    String id = prefix + "-" + UUID.randomUUID().toString().substring(0, 8);
    UserId userId = new UserId(id);
    Instant now = Instant.now();
    users.inTransaction(
        tx -> {
          tx.saveUser(
              User.create(
                  userId, id, email(id + "@school.example"), Role.TEACHER, true, null, now));
          tx.createAuthorization(id + "@school.example", userId, now);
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

  private HttpResponse<String> call(String token, String method, String path, String body)
      throws Exception {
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
    return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
  }
}
