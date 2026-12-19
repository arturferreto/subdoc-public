package com.arturferreto.subdoc.importing;

import static com.arturferreto.subdoc.identity.domain.Emails.email;
import static org.assertj.core.api.Assertions.assertThat;

import com.arturferreto.subdoc.identity.application.port.IdentityStore;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.User;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.support.FirebaseEmulators;
import com.arturferreto.subdoc.support.FirebaseEmulators.Session;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Locale;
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
class ImportsEmulatorIT {

  private static final String COURSES = "name;acronym\r\nInformática;INF\r\nQuímica;QUI\r\n";

  private final FirebaseEmulators emulators = new FirebaseEmulators();
  private final HttpClient http = HttpClient.newHttpClient();

  @LocalServerPort private int port;
  @Autowired private IdentityStore users;
  @Autowired private Firestore firestore;
  @Autowired private JsonMapper json;

  private String admin;
  private String adminEmail;

  @BeforeEach
  void signInAnAdmin() throws Exception {
    emulators.clearFirestore();
    UserId adminId = seedUser(Role.ADMIN);
    adminEmail = adminId.value() + "@school.example";
    admin = signedIn(adminId);
  }

  @Test
  void anAdminImportsAllOrNothingAndTheSameFileAgainDuplicatesNothing() throws Exception {
    HttpResponse<String> invalid =
        upload(admin, "COURSES", "name;acronym\r\nInformática;INF\r\n;QUI\r\n");
    assertThat(invalid.statusCode()).as(invalid.body()).isEqualTo(201);
    JsonNode job = json.readTree(invalid.body());
    assertThat(job.get("status").asString()).isEqualTo("VALIDATED");
    assertThat(job.get("file_name").asString()).isEqualTo("cursos.csv");
    assertThat(job.get("total_rows").asInt()).isEqualTo(2);
    assertThat(job.get("error_rows").asInt()).isEqualTo(1);
    assertThat(job.get("preview").size()).isEqualTo(2);
    String id = job.get("id").asString();

    HttpResponse<String> errors =
        call(admin, "GET", "/v1/imports/" + id + "/rows?only_errors=true", null);
    JsonNode line = json.readTree(errors.body()).get("items").get(0);
    assertThat(line.get("row_number").asInt()).isEqualTo(3);
    assertThat(line.has("action")).isFalse();
    assertThat(line.get("errors").get(0).get("column").asString()).isEqualTo("name");
    assertThat(line.get("errors").get(0).get("code").asString()).isEqualTo("REQUIRED");
    assertThat(line.get("errors").get(0).get("message").asString())
        .isEqualTo("Preencha esta coluna.");

    HttpResponse<String> refused = call(admin, "POST", "/v1/imports/" + id + "/confirm", "k1");
    assertThat(refused.statusCode()).isEqualTo(409);
    assertThat(json.readTree(refused.body()).get("code").asString()).isEqualTo("IMPORT_HAS_ERRORS");
    assertThat(firestore.collection("courses").get().get().isEmpty()).isTrue();

    String validId = json.readTree(upload(admin, "COURSES", COURSES).body()).get("id").asString();
    HttpResponse<String> confirmed =
        call(admin, "POST", "/v1/imports/" + validId + "/confirm", "k2");
    assertThat(confirmed.statusCode()).as(confirmed.body()).isEqualTo(200);
    assertThat(json.readTree(confirmed.body()).get("status").asString()).isEqualTo("COMPLETED");
    assertThat(json.readTree(confirmed.body()).get("persisted_rows").asInt()).isEqualTo(2);
    assertThat(firestore.collection("courses").get().get().size()).isEqualTo(2);
    assertThat(call(admin, "POST", "/v1/imports/" + validId + "/confirm", "k2").statusCode())
        .isEqualTo(200);

    JsonNode again = json.readTree(upload(admin, "COURSES", COURSES).body());
    assertThat(again.get("valid_rows").asInt()).isEqualTo(2);
    assertThat(again.get("new_rows").asInt()).isZero();
    assertThat(again.get("update_rows").asInt()).isZero();
    assertThat(firestore.document("import_jobs/" + validId).get().get().getTimestamp("expires_at"))
        .isNotNull();
    assertThat(firestore.collection("import_jobs/" + validId + "/rows").get().get().getDocuments())
        .hasSize(2)
        .extracting((QueryDocumentSnapshot row) -> row.getTimestamp("expires_at"))
        .doesNotContainNull();
  }

  @Test
  void theWholeTimetableGoesInByTypeInDependencyOrder() throws Exception {
    confirmed("COURSES", "name;acronym\r\nInformática;INF\r\n");
    confirmed("SUBJECTS", "name\r\nFísica\r\n");
    confirmed(
        "TIME_SLOTS",
        "name;shift;start_time;end_time;order\r\n1º período;MORNING;07:30;08:20;1\r\n");
    confirmed("CLASSES", "course_acronym;name;year;semester\r\nINF;1º Ano;2026;\r\n");
    confirmed(
        "SUBJECT_OFFERINGS",
        "course_acronym;class_name;class_year;subject_name\r\nINF;1º Ano;2026;Física\r\n");
    String lessons =
        "teacher_email;course_acronym;class_name;class_year;subject_name;weekday;shift;start_time;"
            + "end_time;valid_from;valid_until\r\n";
    confirmed(
        "TEACHING_SCHEDULES",
        lessons + adminEmail + ";INF;1º Ano;2026;Física;MONDAY;MORNING;07:30;08:20;;\r\n");

    assertThat(firestore.collection("teaching_schedules").get().get().size()).isEqualTo(1);
    JsonNode overlap =
        json.readTree(
            upload(
                    admin,
                    "TEACHING_SCHEDULES",
                    lessons
                        + adminEmail
                        + ";INF;1º Ano;2026;Física;MONDAY;MORNING;07:30;08:20;2026-03-02;\r\n")
                .body());
    assertThat(overlap.get("preview").get(0).get("errors").get(0).get("code").asString())
        .isEqualTo("TEACHING_SCHEDULE_CONFLICT");
  }

  @Test
  void anOldSubstitutionGoesInWithItsImportAndTheApiShowsIt() throws Exception {
    String substitute = seedUser(Role.TEACHER).value() + "@school.example";
    confirmed("COURSES", "name;acronym\r\nInformática;INF\r\n");
    confirmed("SUBJECTS", "name\r\nFísica\r\n");
    confirmed(
        "TIME_SLOTS",
        "name;shift;start_time;end_time;order\r\n1º período;MORNING;07:30;08:20;1\r\n");
    confirmed("CLASSES", "course_acronym;name;year;semester\r\nINF;1º Ano;2026;\r\n");
    confirmed(
        "SUBJECT_OFFERINGS",
        "course_acronym;class_name;class_year;subject_name\r\nINF;1º Ano;2026;Física\r\n");
    LocalDate past = LocalDate.now(ZoneId.of("America/Sao_Paulo")).minusDays(10);
    String header =
        "requester_email;course_acronym;class_name;class_year;subject_name;date;shift;time_slots;"
            + "substitution_type;substitute_email;swap_subject_name;swap_date;swap_time_slots;status;"
            + "justification;cancellation_reason\r\n";
    JsonNode job =
        json.readTree(
            upload(
                    admin,
                    "LEGACY_SUBSTITUTIONS",
                    header
                        + adminEmail
                        + ";INF;1º Ano;2026;Física;"
                        + past
                        + ";MORNING;07:30-08:20;ACTIVITY_APPLICATION;"
                        + substitute
                        + ";;;;COMPLETED;Consulta médica;\r\n")
                .body());
    assertThat(job.get("error_rows").asInt()).as(job.toString()).isZero();
    String jobId = job.get("id").asString();
    assertThat(call(admin, "POST", "/v1/imports/" + jobId + "/confirm", "k1").statusCode())
        .isEqualTo(200);

    QueryDocumentSnapshot doc =
        firestore.collection("substitutions").get().get().getDocuments().getFirst();
    assertThat(doc.getString("origin")).isEqualTo("IMPORT");
    assertThat(doc.getString("import_job_id")).isEqualTo(jobId);
    assertThat(doc.getString("status")).isEqualTo("COMPLETED");
    HttpResponse<String> detail = call(admin, "GET", "/v1/substitutions/" + doc.getId(), null);
    assertThat(detail.statusCode()).as(detail.body()).isEqualTo(200);
    assertThat(json.readTree(detail.body()).get("origin").asString()).isEqualTo("IMPORT");
    assertThat(firestore.collection("schedule_locks").get().get().isEmpty()).isTrue();
    assertThat(firestore.collection("notifications").get().get().isEmpty()).isTrue();
  }

  @Test
  void theLinesComeInPagesWithACursor() throws Exception {
    String id =
        json.readTree(upload(admin, "COURSES", "name;acronym\r\nA;A\r\nB;B\r\nC;C\r\n").body())
            .get("id")
            .asString();

    JsonNode first =
        json.readTree(call(admin, "GET", "/v1/imports/" + id + "/rows?limit=2", null).body());
    assertThat(first.get("items").size()).isEqualTo(2);
    String cursor = first.get("next_cursor").asString();
    JsonNode second =
        json.readTree(
            call(admin, "GET", "/v1/imports/" + id + "/rows?limit=2&cursor=" + cursor, null)
                .body());
    assertThat(second.get("items").get(0).get("row_number").asInt()).isEqualTo(4);
    assertThat(second.get("next_cursor").isNull()).isTrue();
    assertThat(call(admin, "GET", "/v1/imports/nobody", null).statusCode()).isEqualTo(404);
  }

  @Test
  void anInvalidFileIsA400OnTheFileWithTheTextTheAppShows() throws Exception {
    assertFileError(
        upload(admin, "COURSES", "nome;sigla\r\nInformática;INF\r\n"),
        "As colunas não batem com o modelo. Baixe o modelo e confira os nomes.");
    assertFileError(
        upload(admin, "COURSES", "name;acronym\r\n" + "x".repeat(10 * 1024 * 1024)),
        "O arquivo tem mais de 10 MB. Divida em partes menores.");
    assertThat(firestore.collection("import_jobs").get().get().isEmpty()).isTrue();
  }

  @Test
  void aCellOverTheCapIsAnErrorOfItsLineAndTheJobIsSaved() throws Exception {
    HttpResponse<String> response =
        upload(admin, "COURSES", "name;acronym\r\n" + "x".repeat(1_500_000) + ";TQ\r\n");

    assertThat(response.statusCode()).isEqualTo(201);
    JsonNode line = json.readTree(response.body()).get("preview").get(0);
    assertThat(line.get("errors").get(0).get("code").asString()).isEqualTo("MAX_LENGTH");
    assertThat(line.get("data").get("name").asString()).hasSize(2_001);
  }

  @Test
  void theTemplateDownloadsAsExcelOpensIt() throws Exception {
    HttpResponse<String> template = call(admin, "GET", "/v1/import-templates/TIME_SLOTS", null);

    assertThat(template.statusCode()).isEqualTo(200);
    assertThat(template.headers().firstValue("Content-Type").orElseThrow()).startsWith("text/csv");
    assertThat(template.headers().firstValue("Content-Disposition").orElseThrow())
        .contains("modelo_horarios.csv");
    assertThat(template.body()).startsWith("\uFEFFname;shift;start_time;end_time;order\r\n");
    assertThat(call(admin, "GET", "/v1/import-templates/NOTHING", null).statusCode())
        .isEqualTo(400);
  }

  @Test
  void theFileNameTheAppPercentEncodesIsKeptDecoded() throws Exception {
    JsonNode job =
        json.readTree(
            upload(admin, "COURSES", "Cursos%20T%C3%A9cnicos%202026.csv", COURSES).body());

    assertThat(job.get("file_name").asString()).isEqualTo("Cursos Técnicos 2026.csv");
  }

  @Test
  void onlyAnAdminImports() throws Exception {
    String teacher = signedIn(seedUser(Role.TEACHER));

    assertThat(upload(teacher, "COURSES", COURSES).statusCode()).isEqualTo(403);
    assertThat(call(teacher, "GET", "/v1/import-templates/COURSES", null).statusCode())
        .isEqualTo(403);
    assertThat(call(teacher, "GET", "/v1/imports/any", null).statusCode()).isEqualTo(403);
  }

  private void confirmed(String type, String content) throws Exception {
    JsonNode job = json.readTree(upload(admin, type, content).body());
    assertThat(job.get("error_rows").asInt()).as(type + " " + job).isZero();
    HttpResponse<String> done =
        call(
            admin,
            "POST",
            "/v1/imports/" + job.get("id").asString() + "/confirm",
            UUID.randomUUID().toString());
    assertThat(done.statusCode()).as(type + " " + done.body()).isEqualTo(200);
  }

  private void assertFileError(HttpResponse<String> response, String message) throws Exception {
    assertThat(response.statusCode()).as(response.body()).isEqualTo(400);
    JsonNode problem = json.readTree(response.body());
    assertThat(problem.get("code").asString()).isEqualTo("VALIDATION_ERROR");
    assertThat(problem.get("errors").get(0).get("field").asString()).isEqualTo("file");
    assertThat(problem.get("errors").get(0).get("message").asString()).isEqualTo(message);
  }

  private HttpResponse<String> upload(String token, String type, String content) throws Exception {
    return upload(token, type, "cursos.csv", content);
  }

  private HttpResponse<String> upload(String token, String type, String fileName, String content)
      throws Exception {
    String boundary = "subdoc-" + UUID.randomUUID();
    String head =
        "--"
            + boundary
            + "\r\nContent-Disposition: form-data; name=\"import_type\"\r\n\r\n"
            + type
            + "\r\n--"
            + boundary
            + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\""
            + fileName
            + "\"\r\nContent-Type: text/csv\r\n\r\n";
    return http.send(
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/v1/imports"))
            .header("Authorization", "Bearer " + token)
            .header("Content-Type", "multipart/form-data; boundary=" + boundary)
            .POST(
                BodyPublishers.concat(
                    BodyPublishers.ofString(head),
                    BodyPublishers.ofString(content),
                    BodyPublishers.ofString("\r\n--" + boundary + "--\r\n")))
            .build(),
        HttpResponse.BodyHandlers.ofString());
  }

  private HttpResponse<String> call(String token, String method, String path, String idempotencyKey)
      throws Exception {
    HttpRequest.Builder request =
        HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
            .header("Authorization", "Bearer " + token)
            .method(method, BodyPublishers.noBody());
    if (idempotencyKey != null) {
      request.header("Idempotency-Key", idempotencyKey);
    }
    return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
  }

  private UserId seedUser(Role role) {
    String id =
        role.name().toLowerCase(Locale.ROOT) + "-" + UUID.randomUUID().toString().substring(0, 8);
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
                .POST(BodyPublishers.noBody())
                .build(),
            HttpResponse.BodyHandlers.ofString());
    assertThat(login.statusCode()).as(login.body()).isEqualTo(200);
    return emulators.refresh(session);
  }
}
