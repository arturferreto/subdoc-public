package com.arturferreto.subdoc.support;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.UUID;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

public final class FirebaseEmulators {

  public static final String PROJECT_ID = "demo-subdoc";
  private static final String API_KEY = "fake-api-key";

  private final HttpClient http = HttpClient.newHttpClient();
  private final JsonMapper json = JsonMapper.builder().build();
  private final String authHost = requireEnv("FIREBASE_AUTH_EMULATOR_HOST");
  private final String firestoreHost = requireEnv("FIRESTORE_EMULATOR_HOST");

  public record Session(String uid, String idToken, String refreshToken) {}

  public Session signInWithGoogle(String email) {
    String googleIdToken =
        json.writeValueAsString(
            Map.of(
                "sub",
                "google-" + UUID.randomUUID(),
                "email",
                email,
                "email_verified",
                true,
                "picture",
                "https://photo.example/" + UUID.randomUUID() + ".png"));
    String postBody =
        "id_token="
            + URLEncoder.encode(googleIdToken, StandardCharsets.UTF_8)
            + "&providerId=google.com";
    JsonNode body =
        postJson(
            "/identitytoolkit.googleapis.com/v1/accounts:signInWithIdp?key=" + API_KEY,
            Map.of(
                "postBody",
                postBody,
                "requestUri",
                "http://localhost",
                "returnSecureToken",
                true,
                "returnIdpCredential",
                true));
    return new Session(
        body.get("localId").asString(),
        body.get("idToken").asString(),
        body.get("refreshToken").asString());
  }

  public String refresh(Session session) {
    HttpRequest request =
        HttpRequest.newBuilder(
                URI.create(
                    "http://" + authHost + "/securetoken.googleapis.com/v1/token?key=" + API_KEY))
            .header("Content-Type", "application/x-www-form-urlencoded")
            .POST(
                HttpRequest.BodyPublishers.ofString(
                    "grant_type=refresh_token&refresh_token="
                        + URLEncoder.encode(session.refreshToken(), StandardCharsets.UTF_8)))
            .build();
    return send(request).get("id_token").asString();
  }

  public void clearFirestore() {
    HttpRequest request =
        HttpRequest.newBuilder(
                URI.create(
                    "http://"
                        + firestoreHost
                        + "/emulator/v1/projects/"
                        + PROJECT_ID
                        + "/databases/(default)/documents"))
            .DELETE()
            .build();
    send(request);
  }

  private JsonNode postJson(String path, Map<String, Object> payload) {
    HttpRequest request =
        HttpRequest.newBuilder(URI.create("http://" + authHost + path))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload)))
            .build();
    return send(request);
  }

  private JsonNode send(HttpRequest request) {
    try {
      HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString());
      assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
      return json.readTree(response.body().isEmpty() ? "{}" : response.body());
    } catch (java.io.IOException e) {
      throw new IllegalStateException("Emulator call failed", e);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    }
  }

  private static String requireEnv(String name) {
    String value = System.getenv(name);
    assertThat(value)
        .as(name + ": run the integration tests with 'firebase emulators:exec'")
        .isNotBlank();
    return value;
  }
}
