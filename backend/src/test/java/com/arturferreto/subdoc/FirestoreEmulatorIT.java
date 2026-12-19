package com.arturferreto.subdoc;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.Firestore;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
class FirestoreEmulatorIT {

  private final HttpClient http = HttpClient.newHttpClient();

  @LocalServerPort private int port;
  @Autowired private Firestore firestore;
  @Autowired private JsonMapper json;

  @BeforeAll
  static void requireEmulators() {
    assertThat(System.getenv("FIRESTORE_EMULATOR_HOST"))
        .as("FIRESTORE_EMULATOR_HOST: run the integration tests with 'firebase emulators:exec'")
        .isNotBlank();
  }

  @Test
  void writesAndReadsADocument() throws Exception {
    String id = "it-" + UUID.randomUUID();
    Map<String, Object> data = Map.of("name", "walking skeleton", "count", 3L);

    firestore.collection("it_documents").document(id).set(data).get();
    DocumentSnapshot read = firestore.collection("it_documents").document(id).get().get();

    assertThat(read.exists()).isTrue();
    assertThat(read.getData()).isEqualTo(data);
  }

  @Test
  void healthEndpointReadsFirestore() throws Exception {
    firestore.collection("system").document("health").set(Map.of("ok", true)).get();

    HttpResponse<String> response = get("/v1/health");

    assertThat(response.statusCode()).isEqualTo(200);
    JsonNode body = json.readTree(response.body());
    assertThat(body.get("status").asString()).isEqualTo("UP");
    assertThat(body.get("firestore").asString()).isEqualTo("UP");
    assertThat(body.get("version").asString()).isNotBlank();
  }

  @Test
  void actuatorHealthIsPublic() throws Exception {
    assertThat(get("/actuator/health").statusCode()).isEqualTo(200);
    assertThat(get("/actuator/health/liveness").statusCode()).isEqualTo(200);
  }

  @Test
  void protectedRoutesAnswerWithAProblemDetail() throws Exception {
    HttpResponse<String> response = get("/v1/me");

    assertThat(response.statusCode()).isEqualTo(401);
    assertThat(response.headers().firstValue("Content-Type")).hasValue("application/problem+json");
    JsonNode body = json.readTree(response.body());
    assertThat(body.get("code").asString()).isEqualTo("UNAUTHENTICATED");
    assertThat(body.get("trace_id").asString()).matches("[0-9a-f]{32}");
  }

  private HttpResponse<String> get(String path) throws Exception {
    HttpRequest request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).GET().build();
    return http.send(request, HttpResponse.BodyHandlers.ofString());
  }
}
