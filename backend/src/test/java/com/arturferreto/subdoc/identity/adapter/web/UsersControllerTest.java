package com.arturferreto.subdoc.identity.adapter.web;

import static com.arturferreto.subdoc.identity.domain.Emails.email;
import static org.assertj.core.api.Assertions.assertThat;

import com.arturferreto.subdoc.identity.application.CreateUser;
import com.arturferreto.subdoc.identity.application.GetDeactivationImpact;
import com.arturferreto.subdoc.identity.application.InMemoryIdentityStore;
import com.arturferreto.subdoc.identity.application.RecordingDeactivationCascade;
import com.arturferreto.subdoc.identity.application.RecordingIdentityProviderAdmin;
import com.arturferreto.subdoc.identity.application.ResetUserAccess;
import com.arturferreto.subdoc.identity.application.ResolveCurrentUser;
import com.arturferreto.subdoc.identity.application.UpdateUser;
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
    controllers = UsersController.class,
    excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class)
@Import({SecurityConfig.class, Problems.class, UsersControllerTest.Fakes.class})
class UsersControllerTest {

  private static final Instant NOW = Instant.parse("2026-10-14T11:30:00Z");
  private static final String ADMIN = "Bearer uid-root|root@school.example|root";
  private static final String TEACHER = "Bearer uid-ana|ana@school.example|ana";
  private static final String MERGE_PATCH = "application/merge-patch+json";

  @Autowired private MockMvcTester mvc;
  @Autowired private InMemoryIdentityStore store;

  @BeforeEach
  void seed() {
    store.add(user("root", Role.ADMIN).login("uid-root", null, NOW));
    store.add(user("ana", Role.TEACHER).login("uid-ana", null, NOW));
    store.setActiveAdminCount(1);
  }

  @Test
  void anAdminCreatesAUser() {
    MvcTestResult result =
        mvc.post()
            .uri("/v1/users")
            .header("Authorization", ADMIN)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"name\":\"Bia\",\"email\":\"Bia@School.Example\",\"role\":\"TEACHER\"}")
            .exchange();

    assertThat(result).hasStatus(HttpStatus.CREATED);
    assertThat(result).headers().containsHeader("Location");
    assertThat(result).bodyJson().extractingPath("$.email").isEqualTo("bia@school.example");
    assertThat(result).bodyJson().extractingPath("$.is_active").isEqualTo(true);
    assertThat(result).bodyJson().extractingPath("$.created_by_id").isEqualTo("root");
    assertThat(result).bodyJson().extractingPath("$.version").isEqualTo(1);
    assertThat(result).bodyJson().extractingPath("$.last_login_at").isNull();
  }

  @Test
  void aTeacherCannotManageUsers() {
    MvcTestResult result =
        mvc.post()
            .uri("/v1/users")
            .header("Authorization", TEACHER)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"name\":\"Eve\",\"email\":\"eve@school.example\",\"role\":\"ADMIN\"}")
            .exchange();

    assertProblem(result, HttpStatus.FORBIDDEN, "FORBIDDEN");
    assertThat(store.findUserIdByEmail("eve@school.example")).isEmpty();
  }

  @Test
  void theStudentDomainIsAFieldError() {
    MvcTestResult result =
        create(
            "{\"name\":\"Joao\",\"email\":\"joao@students.school.example\",\"role\":\"TEACHER\"}");

    assertProblem(result, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
    assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("email");
    assertThat(result)
        .bodyJson()
        .extractingPath("$.errors[0].code")
        .isEqualTo("INVALID_EMAIL_DOMAIN");
  }

  @Test
  void serverOnlyFieldsAreUnknownFields() {
    MvcTestResult result =
        create(
            "{\"name\":\"Bia\",\"email\":\"bia@school.example\",\"role\":\"TEACHER\",\"version\":9}");

    assertProblem(result, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
    assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("version");
    assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("UNKNOWN_FIELD");
  }

  @Test
  void anUnknownRoleIsAnInvalidValue() {
    MvcTestResult result =
        create("{\"name\":\"Bia\",\"email\":\"bia@school.example\",\"role\":\"BOSS\"}");

    assertProblem(result, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
    assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("role");
    assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("INVALID_VALUE");
  }

  @Test
  void aDuplicateEmailIsAConflict() {
    assertProblem(
        create("{\"name\":\"Ana 2\",\"email\":\"ana@school.example\",\"role\":\"TEACHER\"}"),
        HttpStatus.CONFLICT,
        "EMAIL_ALREADY_AUTHORIZED");
  }

  @Test
  void anAdminRenamesAndPromotesAUser() {
    MvcTestResult result = patch("ana", "\"1\"", "{\"name\":\"Ana Maria\",\"role\":\"ADMIN\"}");

    assertThat(result).hasStatusOk();
    assertThat(result).bodyJson().extractingPath("$.name").isEqualTo("Ana Maria");
    assertThat(result).bodyJson().extractingPath("$.role").isEqualTo("ADMIN");
    assertThat(result).bodyJson().extractingPath("$.version").isEqualTo(2);
  }

  @Test
  void theEmailIsImmutable() {
    MvcTestResult result = patch("ana", "\"1\"", "{\"email\":\"ana.maria@school.example\"}");

    assertProblem(result, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
    assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("email");
    assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("UNKNOWN_FIELD");
    assertThat(store.findUser(new UserId("ana")).orElseThrow().email().value())
        .isEqualTo("ana@school.example");
  }

  @Test
  void nullValuesAreInvalid() {
    MvcTestResult result = patch("ana", "\"1\"", "{\"name\":null,\"is_active\":\"no\"}");

    assertProblem(result, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
    assertThat(result).bodyJson().extractingPath("$.errors.length()").isEqualTo(2);
  }

  @Test
  void ifMatchIsRequiredAndChecked() {
    assertProblem(
        patch("ana", null, "{\"name\":\"X\"}"),
        HttpStatus.PRECONDITION_REQUIRED,
        "PRECONDITION_REQUIRED");
    assertProblem(
        patch("ana", "\"7\"", "{\"name\":\"X\"}"),
        HttpStatus.PRECONDITION_FAILED,
        "VERSION_MISMATCH");
    assertProblem(
        patch("ana", "abc", "{\"name\":\"X\"}"),
        HttpStatus.PRECONDITION_FAILED,
        "VERSION_MISMATCH");
  }

  @Test
  void theLastAdminCannotDemoteThemself() {
    assertProblem(
        patch("root", "\"1\"", "{\"role\":\"TEACHER\"}"), HttpStatus.CONFLICT, "LAST_ADMIN");
  }

  @Test
  void anUnknownUserIsNotFound() {
    assertProblem(patch("ghost", "\"1\"", "{\"name\":\"X\"}"), HttpStatus.NOT_FOUND, "NOT_FOUND");
    assertProblem(patch("bad.id", "\"1\"", "{\"name\":\"X\"}"), HttpStatus.NOT_FOUND, "NOT_FOUND");
  }

  @Test
  void aPlainJsonPatchIsRefused() {
    MvcTestResult result =
        mvc.patch()
            .uri("/v1/users/ana")
            .header("Authorization", ADMIN)
            .header("If-Match", "\"1\"")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"name\":\"X\"}")
            .exchange();

    assertProblem(result, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
  }

  @Test
  void theDeactivationImpactIsZeroBeforeSubstitutionsExist() {
    MvcTestResult result =
        mvc.get()
            .uri("/v1/users/ana/deactivation-impact")
            .header("Authorization", ADMIN)
            .exchange();

    assertThat(result).hasStatusOk();
    assertThat(result).bodyJson().extractingPath("$.requester_open_count").isEqualTo(0);
    assertThat(result).bodyJson().extractingPath("$.requester_past_kept_count").isEqualTo(0);
    assertThat(result).bodyJson().extractingPath("$.substitute_open_count").isEqualTo(0);
    assertThat(result).bodyJson().extractingPath("$.substitute_past_kept_count").isEqualTo(0);
    assertThat(result).bodyJson().extractingPath("$.dependents_flagged_count").isEqualTo(0);
    assertProblem(
        mvc.get()
            .uri("/v1/users/ghost/deactivation-impact")
            .header("Authorization", ADMIN)
            .exchange(),
        HttpStatus.NOT_FOUND,
        "NOT_FOUND");
    assertProblem(
        mvc.get()
            .uri("/v1/users/ana/deactivation-impact")
            .header("Authorization", TEACHER)
            .exchange(),
        HttpStatus.FORBIDDEN,
        "FORBIDDEN");
  }

  @Test
  void resetAccessUnlinksTheUser() {
    MvcTestResult result =
        mvc.post()
            .uri("/v1/users/ana/reset-access")
            .header("Authorization", ADMIN)
            .header("If-Match", "\"1\"")
            .exchange();

    assertThat(result).hasStatus(HttpStatus.NO_CONTENT);
    assertThat(store.findUser(new UserId("ana")).orElseThrow().firebaseUid()).isNull();
  }

  @Test
  void anAdminCannotResetTheirOwnAccess() {
    MvcTestResult result =
        mvc.post()
            .uri("/v1/users/root/reset-access")
            .header("Authorization", ADMIN)
            .header("If-Match", "\"1\"")
            .exchange();

    assertProblem(result, HttpStatus.FORBIDDEN, "FORBIDDEN");
  }

  private MvcTestResult create(String json) {
    return mvc.post()
        .uri("/v1/users")
        .header("Authorization", ADMIN)
        .contentType(MediaType.APPLICATION_JSON)
        .content(json)
        .exchange();
  }

  private MvcTestResult patch(String id, String ifMatch, String json) {
    var request =
        mvc.patch()
            .uri("/v1/users/" + id)
            .header("Authorization", ADMIN)
            .contentType(MERGE_PATCH)
            .content(json);
    if (ifMatch != null) {
      request = request.header("If-Match", ifMatch);
    }
    return request.exchange();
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
    InMemoryIdentityStore store() {
      return new InMemoryIdentityStore();
    }

    @Bean
    RecordingIdentityProviderAdmin providerAdmin() {
      return new RecordingIdentityProviderAdmin();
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
    CreateUser createUser(InMemoryIdentityStore store) {
      return new CreateUser(store, Emails.POLICY, clock);
    }

    @Bean
    UpdateUser updateUser(InMemoryIdentityStore store, RecordingIdentityProviderAdmin admin) {
      return new UpdateUser(store, admin, userId -> {}, new RecordingDeactivationCascade(), clock);
    }

    @Bean
    GetDeactivationImpact getDeactivationImpact(InMemoryIdentityStore store) {
      return new GetDeactivationImpact(store, new RecordingDeactivationCascade());
    }

    @Bean
    ResetUserAccess resetUserAccess(
        InMemoryIdentityStore store, RecordingIdentityProviderAdmin admin) {
      return new ResetUserAccess(store, admin, userId -> {}, clock);
    }
  }
}
