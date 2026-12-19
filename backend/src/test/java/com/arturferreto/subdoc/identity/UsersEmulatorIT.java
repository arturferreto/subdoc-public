package com.arturferreto.subdoc.identity;

import static com.arturferreto.subdoc.identity.domain.Emails.email;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.arturferreto.subdoc.identity.application.port.IdentityStore;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.User;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import com.arturferreto.subdoc.support.FirebaseEmulators;
import com.arturferreto.subdoc.support.FirebaseEmulators.Session;
import com.google.cloud.firestore.Firestore;
import com.google.firebase.auth.FirebaseAuth;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Instant;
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
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class UsersEmulatorIT {

  private final FirebaseEmulators emulators = new FirebaseEmulators();
  private final HttpClient http = HttpClient.newHttpClient();

  @LocalServerPort private int port;
  @Autowired private IdentityStore store;
  @Autowired private Firestore firestore;
  @Autowired private FirebaseAuth auth;
  @Autowired private JsonMapper json;

  @BeforeEach
  void clearDatabase() {
    emulators.clearFirestore();
  }

  @Test
  void anAdminCreatesAUserWhoCanThenLogIn() throws Exception {
    String admin = signedIn(seed("root", Role.ADMIN, 1));
    String email = unique("bia");

    HttpResponse<String> created =
        call(
            "POST",
            "/v1/users",
            admin,
            null,
            "{\"name\":\"Bia\",\"email\":\"" + email + "\",\"role\":\"TEACHER\"}");

    assertThat(created.statusCode()).as(created.body()).isEqualTo(201);
    JsonNode body = json.readTree(created.body());
    assertThat(body.get("email").asString()).isEqualTo(email);
    assertThat(firestore.document("user_authorizations/" + email).get().get().exists()).isTrue();
    assertThat(
            firestore
                .document("teacher_directory/" + body.get("id").asString())
                .get()
                .get()
                .getString("email"))
        .isEqualTo(email);

    Session bia = emulators.signInWithGoogle(email);
    assertThat(call("POST", "/v1/session", bia.idToken(), null, null).statusCode()).isEqualTo(200);
  }

  @Test
  void twoAdminsDemotingEachOtherAtOnceLeaveExactlyOneAdmin() throws Exception {
    UserId a = seed("a", Role.ADMIN, 2);
    UserId b = seed("b", Role.ADMIN, 2);
    String tokenA = signedIn(a);
    String tokenB = signedIn(b);
    CountDownLatch start = new CountDownLatch(1);
    List<Future<HttpResponse<String>>> results = new ArrayList<>();

    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
      for (var demotion : List.of(Map.entry(tokenA, b), Map.entry(tokenB, a))) {
        results.add(
            executor.submit(
                () -> {
                  start.await();
                  return patch(
                      demotion.getKey(), demotion.getValue(), "\"1\"", "{\"role\":\"TEACHER\"}");
                }));
      }
      start.countDown();
    }

    List<Integer> statuses = new ArrayList<>();
    for (Future<HttpResponse<String>> result : results) {
      statuses.add(result.get().statusCode());
    }
    assertThat(statuses).containsExactlyInAnyOrder(200, 409);
    assertThat(firestore.document("system/admin_stats").get().get().getLong("active_admin_count"))
        .isEqualTo(1L);
    long admins =
        List.of(a, b).stream()
            .map(id -> store.findUser(id).orElseThrow())
            .filter(User::isActiveAdmin)
            .count();
    assertThat(admins).isEqualTo(1);
  }

  @Test
  void theEmailCannotBeChanged() throws Exception {
    String admin = signedIn(seed("root", Role.ADMIN, 1));
    UserId ana = seed("ana", Role.TEACHER, 1);

    HttpResponse<String> response =
        patch(admin, ana, "\"1\"", "{\"email\":\"other@school.example\"}");

    assertThat(response.statusCode()).isEqualTo(400);
    assertThat(json.readTree(response.body()).get("errors").get(0).get("code").asString())
        .isEqualTo("UNKNOWN_FIELD");
    assertThat(store.findUser(ana).orElseThrow().email().value())
        .isEqualTo(ana.value() + "@school.example");
  }

  @Test
  void deactivationAppliesToTheNextCallAndCleansUp() throws Exception {
    String admin = signedIn(seed("root", Role.ADMIN, 1));
    UserId ana = seed("ana", Role.TEACHER, 1);
    Session anaSession = emulators.signInWithGoogle(ana.value() + "@school.example");
    assertThat(call("POST", "/v1/session", anaSession.idToken(), null, null).statusCode())
        .isEqualTo(200);
    firestore
        .document("devices/install-1")
        .set(Map.of("user_id", ana.value(), "fcm_token", "t"))
        .get();

    HttpResponse<String> response = patch(admin, ana, "\"1\"", "{\"is_active\":false}");

    assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
    String anaToken = emulators.signInWithGoogle(ana.value() + "@school.example").idToken();
    HttpResponse<String> me = call("GET", "/v1/me", anaToken, null, null);
    assertThat(me.statusCode()).as(me.body()).isEqualTo(403);
    assertThat(json.readTree(me.body()).get("code").asString()).isEqualTo("USER_INACTIVE");
    assertThat(firestore.document("devices/install-1").get().get().exists()).isFalse();
    assertThat(auth.getUser(anaSession.uid()).getTokensValidAfterTimestamp()).isPositive();
    assertThat(
            firestore
                .document("teacher_directory/" + ana.value())
                .get()
                .get()
                .getBoolean("is_active"))
        .isFalse();
  }

  @Test
  void aPromotionAppliesToTheNextCall() throws Exception {
    String admin = signedIn(seed("root", Role.ADMIN, 1));
    UserId ana = seed("ana", Role.TEACHER, 1);
    String anaToken = signedIn(ana);
    String body = "{\"name\":\"Caio\",\"email\":\"" + unique("caio") + "\",\"role\":\"TEACHER\"}";
    assertThat(call("POST", "/v1/users", anaToken, null, body).statusCode()).isEqualTo(403);

    assertThat(patch(admin, ana, "\"1\"", "{\"role\":\"ADMIN\"}").statusCode()).isEqualTo(200);

    assertThat(call("POST", "/v1/users", anaToken, null, body).statusCode()).isEqualTo(201);
  }

  @Test
  void resetAccessLetsANewAccountLink() throws Exception {
    String admin = signedIn(seed("root", Role.ADMIN, 1));
    UserId ana = seed("ana", Role.TEACHER, 1);
    Session old = emulators.signInWithGoogle(ana.value() + "@school.example");
    assertThat(call("POST", "/v1/session", old.idToken(), null, null).statusCode()).isEqualTo(200);
    auth.deleteUser(old.uid());
    Session renewed = emulators.signInWithGoogle(ana.value() + "@school.example");
    assertThat(call("POST", "/v1/session", renewed.idToken(), null, null).statusCode())
        .isEqualTo(409);

    HttpResponse<String> reset =
        call("POST", "/v1/users/" + ana.value() + "/reset-access", admin, "\"1\"", null);

    assertThat(reset.statusCode()).as(reset.body()).isEqualTo(204);
    assertThat(call("POST", "/v1/session", renewed.idToken(), null, null).statusCode())
        .isEqualTo(200);
  }

  @Test
  void aStoredUserWithAForeignDomainFailsToLoad() throws Exception {
    firestore
        .document("users/foreign")
        .set(Map.of("name", "Eve", "email", "eve@gmail.com", "role", "ADMIN", "is_active", true))
        .get();

    ListAppender<ILoggingEvent> logs = new ListAppender<>();
    Logger logger = (Logger) LoggerFactory.getLogger("com.arturferreto.subdoc.identity");
    logs.start();
    logger.addAppender(logs);
    try {
      assertThatThrownBy(() -> store.findUser(new UserId("foreign")))
          .isInstanceOfSatisfying(
              DomainException.class,
              ex -> assertThat(ex.code()).isEqualTo(ProblemCode.EMAIL_DOMAIN_NOT_ALLOWED));
    } finally {
      logger.detachAppender(logs);
    }
    assertThat(logs.list)
        .anySatisfy(
            event -> {
              assertThat(event.getLevel()).isEqualTo(Level.ERROR);
              assertThat(event.getFormattedMessage()).contains("foreign");
            });
  }

  @Test
  void twoAdminsAuthorizingTheSameEmailAtOnceCreateItOnce() throws Exception {
    String admin = signedIn(seed("root", Role.ADMIN, 1));
    String email = unique("twin");
    String body = "{\"name\":\"Twin\",\"email\":\"" + email + "\",\"role\":\"TEACHER\"}";
    CountDownLatch start = new CountDownLatch(1);
    List<Future<HttpResponse<String>>> results = new ArrayList<>();

    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
      for (int i = 0; i < 2; i++) {
        results.add(
            executor.submit(
                () -> {
                  start.await();
                  return call("POST", "/v1/users", admin, null, body);
                }));
      }
      start.countDown();
    }

    List<Integer> statuses = new ArrayList<>();
    for (Future<HttpResponse<String>> result : results) {
      statuses.add(result.get().statusCode());
    }
    assertThat(statuses).containsExactlyInAnyOrder(201, 409);
    assertThat(
            firestore.collection("users").whereEqualTo("email", email).get().get().getDocuments())
        .hasSize(1);
  }

  @Test
  void creatingAnExistingEmailIndexFailsEvenWithoutReadingItFirst() {
    UserId ana = seed("ana", Role.TEACHER, 0);

    assertThatThrownBy(
            () ->
                store.inTransaction(
                    tx -> {
                      tx.createAuthorization(ana.value() + "@school.example", ana, Instant.now());
                      return null;
                    }))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> assertThat(ex.code()).isEqualTo(ProblemCode.EMAIL_ALREADY_AUTHORIZED));
  }

  private UserId seed(String name, Role role, long adminCount) {
    String id = name + "-" + UUID.randomUUID().toString().substring(0, 8);
    UserId userId = new UserId(id);
    Instant now = Instant.now();
    store.inTransaction(
        tx -> {
          tx.saveUser(
              User.create(userId, id, email(id + "@school.example"), role, true, null, now));
          tx.createAuthorization(id + "@school.example", userId, now);
          tx.saveActiveAdminCount(adminCount);
          return null;
        });
    return userId;
  }

  private String signedIn(UserId id) throws Exception {
    Session session = emulators.signInWithGoogle(id.value() + "@school.example");
    HttpResponse<String> login = call("POST", "/v1/session", session.idToken(), null, null);
    assertThat(login.statusCode()).as(login.body()).isEqualTo(200);
    return emulators.refresh(session);
  }

  private HttpResponse<String> patch(String token, UserId id, String ifMatch, String body)
      throws Exception {
    HttpRequest request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/v1/users/" + id.value()))
            .header("Authorization", "Bearer " + token)
            .header("If-Match", ifMatch)
            .header("Content-Type", "application/merge-patch+json")
            .method("PATCH", HttpRequest.BodyPublishers.ofString(body))
            .build();
    return http.send(request, HttpResponse.BodyHandlers.ofString());
  }

  private HttpResponse<String> call(
      String method, String path, String token, String ifMatch, String body) throws Exception {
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
    if (ifMatch != null) {
      request.header("If-Match", ifMatch);
    }
    return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
  }

  private static String unique(String name) {
    return name + "-" + UUID.randomUUID().toString().substring(0, 8) + "@school.example";
  }
}
