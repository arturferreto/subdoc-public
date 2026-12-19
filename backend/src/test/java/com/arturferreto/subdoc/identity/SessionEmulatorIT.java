package com.arturferreto.subdoc.identity;

import static com.arturferreto.subdoc.identity.domain.Emails.email;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arturferreto.subdoc.identity.application.BootstrapFirstAdmin;
import com.arturferreto.subdoc.identity.application.BootstrapFirstAdmin.Outcome;
import com.arturferreto.subdoc.identity.application.port.IdentityStore;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.User;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.support.FirebaseEmulators;
import com.arturferreto.subdoc.support.FirebaseEmulators.Session;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import com.google.firebase.auth.AuthErrorCode;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.UserRecord;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class SessionEmulatorIT {

  private static final UserId ADMIN = new UserId("admin");

  private final FirebaseEmulators emulators = new FirebaseEmulators();
  private final HttpClient http = HttpClient.newHttpClient();

  @LocalServerPort private int port;
  @Autowired private IdentityStore store;
  @Autowired private Firestore firestore;
  @Autowired private FirebaseAuth auth;
  @Autowired private BootstrapFirstAdmin bootstrap;
  @Autowired private JsonMapper json;

  @BeforeEach
  void clearDatabase() {
    emulators.clearFirestore();
  }

  @Test
  void teacherDomainIsAllowedWithUpperCaseAndTheSessionWorksAfterTheRefresh() throws Exception {
    String email = unique("ana");
    UserId id = authorize(email, Role.TEACHER, true);
    Session session = emulators.signInWithGoogle(email.toUpperCase());

    HttpResponse<String> login = call("POST", "/v1/session", session.idToken());

    assertThat(login.statusCode()).as(login.body()).isEqualTo(200);
    JsonNode me = json.readTree(login.body());
    assertThat(me.get("id").asString()).isEqualTo(id.value());
    assertThat(me.get("email").asString()).isEqualTo(email);
    assertThat(me.get("is_active").asBoolean()).isTrue();

    User linked = store.findUser(id).orElseThrow();
    assertThat(linked.firebaseUid()).isEqualTo(session.uid());
    assertThat(linked.lastLoginAt()).isNotNull();
    assertThat(linked.photoUrl()).startsWith("https://photo.example/");
    assertThat(auth.getUser(session.uid()).getCustomClaims())
        .containsEntry("app_user_id", id.value());

    DocumentSnapshot directory = firestore.document("teacher_directory/" + id.value()).get().get();
    assertThat(directory.getString("email")).isEqualTo(email);
    assertThat(directory.getString("photo_url")).isEqualTo(linked.photoUrl());
    assertThat(directory.getBoolean("can_substitute")).isTrue();
    assertThat(directory.contains("role")).isFalse();
    assertThat(directory.contains("firebase_uid")).isFalse();

    String refreshed = emulators.refresh(session);
    HttpResponse<String> current = call("GET", "/v1/me", refreshed);
    assertThat(current.statusCode()).as(current.body()).isEqualTo(200);
    assertThat(json.readTree(current.body()).get("id").asString()).isEqualTo(id.value());
  }

  @Test
  void theTermsAcceptanceIsStoredWithItsHistoryAndOutOfTheDirectory() throws Exception {
    String email = unique("terms");
    UserId id = authorize(email, Role.TEACHER, true);
    Session session = emulators.signInWithGoogle(email);

    JsonNode first = json.readTree(call("POST", "/v1/session", session.idToken()).body());
    assertThat(first.get("terms_acceptance").isNull()).isTrue();

    String token = emulators.refresh(session);
    HttpResponse<String> accepted = accept(token, "1.0");
    assertThat(accepted.statusCode()).as(accepted.body()).isEqualTo(200);
    JsonNode acceptance = json.readTree(accepted.body()).get("terms_acceptance");
    assertThat(acceptance.get("version").asString()).isEqualTo("1.0");
    Instant at = Instant.parse(acceptance.get("accepted_at").asString());

    HttpResponse<String> repeated = accept(token, "1.0");
    assertThat(json.readTree(repeated.body()).get("terms_acceptance")).isEqualTo(acceptance);
    HttpResponse<String> login = call("POST", "/v1/session", token);
    assertThat(json.readTree(login.body()).get("terms_acceptance")).isEqualTo(acceptance);
    assertThat(json.readTree(call("GET", "/v1/me", token).body()).get("terms_acceptance"))
        .isEqualTo(acceptance);

    assertThat(accept(token, "1.1").statusCode()).isEqualTo(200);

    DocumentSnapshot stored = firestore.document("users/" + id.value()).get().get();
    assertThat(stored.getString("terms_acceptance.version")).isEqualTo("1.1");
    assertThat(firestore.document("teacher_directory/" + id.value()).get().get().getData())
        .doesNotContainKey("terms_acceptance");
    var history =
        firestore
            .collection("users/" + id.value() + "/terms_acceptances")
            .orderBy("accepted_at")
            .get()
            .get()
            .getDocuments();
    assertThat(history).extracting(doc -> doc.getString("version")).containsExactly("1.0", "1.1");
    assertThat(history.getFirst().getTimestamp("accepted_at").toDate().toInstant()).isEqualTo(at);
  }

  @Test
  void studentDomainIsBlockedAndTheAuthAccountIsDeleted() throws Exception {
    Session session = emulators.signInWithGoogle(unique("joao", "students.school.example"));

    HttpResponse<String> login = call("POST", "/v1/session", session.idToken());

    assertProblem(login, 403, "EMAIL_DOMAIN_NOT_ALLOWED");
    assertAccountDeleted(session.uid());
  }

  @Test
  void unauthorizedUserIsBlockedAndTheAuthAccountIsDeleted() throws Exception {
    Session session = emulators.signInWithGoogle(unique("nobody"));

    HttpResponse<String> login = call("POST", "/v1/session", session.idToken());

    assertProblem(login, 403, "USER_NOT_AUTHORIZED");
    assertAccountDeleted(session.uid());
  }

  @Test
  void inactiveUserIsBlockedAtLoginAndKeepsTheAuthAccount() throws Exception {
    String email = unique("off");
    authorize(email, Role.TEACHER, false);
    Session session = emulators.signInWithGoogle(email);

    assertProblem(call("POST", "/v1/session", session.idToken()), 403, "USER_INACTIVE");
    assertThat(auth.getUser(session.uid()).getUid()).isEqualTo(session.uid());
  }

  @Test
  void deactivationAppliesToTheNextCallOfAnOpenSession() throws Exception {
    String email = unique("bia");
    UserId id = authorize(email, Role.TEACHER, true);
    Session session = emulators.signInWithGoogle(email);
    assertThat(call("POST", "/v1/session", session.idToken()).statusCode()).isEqualTo(200);
    String token = emulators.refresh(session);
    assertThat(call("GET", "/v1/me", token).statusCode()).isEqualTo(200);

    store.inTransaction(
        tx -> {
          User user = tx.user(id).orElseThrow();
          tx.saveUser(user.withActive(false, ADMIN, Instant.now()));
          return null;
        });

    assertProblem(call("GET", "/v1/me", token), 403, "USER_INACTIVE");
  }

  @Test
  void aSecondFirebaseAccountForTheSameEmailIsALinkConflict() throws Exception {
    String email = unique("caio");
    authorize(email, Role.TEACHER, true);
    Session first = emulators.signInWithGoogle(email);
    assertThat(call("POST", "/v1/session", first.idToken()).statusCode()).isEqualTo(200);
    auth.deleteUser(first.uid());

    Session second = emulators.signInWithGoogle(email);

    assertProblem(call("POST", "/v1/session", second.idToken()), 409, "ACCOUNT_LINK_CONFLICT");
    assertProblem(call("GET", "/v1/me", second.idToken()), 401, "UNAUTHENTICATED");
  }

  @Test
  void aGoogleAccountRenamedAfterTheLinkIsALinkConflictAndCannotLogInAgain() throws Exception {
    String email = unique("dora");
    authorize(email, Role.TEACHER, true);
    Session session = emulators.signInWithGoogle(email);
    assertThat(call("POST", "/v1/session", session.idToken()).statusCode()).isEqualTo(200);

    auth.updateUser(
        new UserRecord.UpdateRequest(session.uid())
            .setEmail(unique("dora.renamed"))
            .setEmailVerified(true));
    String renamed = emulators.refresh(session);

    assertProblem(call("GET", "/v1/me", renamed), 409, "ACCOUNT_LINK_CONFLICT");
    assertProblem(call("POST", "/v1/session", renamed), 403, "USER_NOT_AUTHORIZED");
    assertAccountDeleted(session.uid());
  }

  @Test
  void anInvalidTokenIsUnauthenticated() throws Exception {
    assertProblem(call("GET", "/v1/me", "not-a-token"), 401, "UNAUTHENTICATED");
    assertProblem(call("POST", "/v1/session", "not-a-token"), 401, "UNAUTHENTICATED");
  }

  @Test
  void bootstrapCreatesTheFirstAdminOnlyOnce() throws Exception {
    String email = unique("direcao");

    assertThat(bootstrap.run(email, "Direção")).isEqualTo(Outcome.CREATED);
    assertThat(bootstrap.run(unique("other"), "Other")).isEqualTo(Outcome.SKIPPED);

    UserId id = store.findUserIdByEmail(email).orElseThrow();
    assertThat(store.findUser(id).orElseThrow().isActiveAdmin()).isTrue();
    DocumentSnapshot stats = firestore.document("system/admin_stats").get().get();
    assertThat(stats.getLong("active_admin_count")).isEqualTo(1L);

    Session session = emulators.signInWithGoogle(email);
    HttpResponse<String> login = call("POST", "/v1/session", session.idToken());
    assertThat(json.readTree(login.body()).get("role").asString()).isEqualTo("ADMIN");
  }

  private UserId authorize(String email, Role role, boolean active) {
    UserId id = store.newUserId();
    Instant now = Instant.now();
    store.inTransaction(
        tx -> {
          User user = User.create(id, "Test User", email(email), role, true, ADMIN, now);
          tx.saveUser(active ? user : user.withActive(false, ADMIN, now));
          tx.createAuthorization(email, id, now);
          return null;
        });
    return id;
  }

  private void assertAccountDeleted(String uid) {
    assertThatThrownBy(() -> auth.getUser(uid))
        .isInstanceOfSatisfying(
            FirebaseAuthException.class,
            e -> assertThat(e.getAuthErrorCode()).isEqualTo(AuthErrorCode.USER_NOT_FOUND));
  }

  private void assertProblem(HttpResponse<String> response, int status, String code) {
    assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
    assertThat(response.headers().firstValue("Content-Type")).hasValue("application/problem+json");
    assertThat(json.readTree(response.body()).get("code").asString()).isEqualTo(code);
  }

  private HttpResponse<String> accept(String idToken, String version) throws Exception {
    HttpRequest request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/v1/me/terms-acceptance"))
            .header("Authorization", "Bearer " + idToken)
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString("{\"version\":\"" + version + "\"}"))
            .build();
    return http.send(request, HttpResponse.BodyHandlers.ofString());
  }

  private HttpResponse<String> call(String method, String path, String idToken) throws Exception {
    HttpRequest request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
            .header("Authorization", "Bearer " + idToken)
            .method(method, HttpRequest.BodyPublishers.noBody())
            .build();
    return http.send(request, HttpResponse.BodyHandlers.ofString());
  }

  private static String unique(String name) {
    return unique(name, "school.example");
  }

  private static String unique(String name, String domain) {
    return name + "-" + UUID.randomUUID().toString().substring(0, 8) + "@" + domain;
  }
}
