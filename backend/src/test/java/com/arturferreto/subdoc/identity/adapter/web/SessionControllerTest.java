package com.arturferreto.subdoc.identity.adapter.web;

import static com.arturferreto.subdoc.identity.domain.Emails.email;
import static org.assertj.core.api.Assertions.assertThat;

import com.arturferreto.subdoc.identity.application.AcceptTerms;
import com.arturferreto.subdoc.identity.application.GetMe;
import com.arturferreto.subdoc.identity.application.InMemoryIdentityStore;
import com.arturferreto.subdoc.identity.application.RecordingIdentityProviderAdmin;
import com.arturferreto.subdoc.identity.application.ResolveCurrentUser;
import com.arturferreto.subdoc.identity.application.StartSession;
import com.arturferreto.subdoc.identity.application.port.IdTokenVerifier;
import com.arturferreto.subdoc.identity.domain.EmailDomainPolicy;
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
import java.util.Set;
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
    controllers = SessionController.class,
    excludeAutoConfiguration = UserDetailsServiceAutoConfiguration.class)
@Import({SecurityConfig.class, Problems.class, SessionControllerTest.Fakes.class})
class SessionControllerTest {

  private static final Instant NOW = Instant.parse("2026-10-14T11:30:00Z");
  private static final UserId ANA = new UserId("ana");

  @Autowired private MockMvcTester mvc;
  @Autowired private InMemoryIdentityStore store;
  @Autowired private RecordingIdentityProviderAdmin auth;

  @Test
  void loginReturnsTheCurrentUserInTheContractShape() {
    store.add(teacher("ana@school.example"));

    MvcTestResult result = login("uid-1|Ana@School.Example|");

    assertThat(result).hasStatusOk().hasContentType(MediaType.APPLICATION_JSON);
    assertThat(result).headers().hasValue("Cache-Control", "no-store");
    assertThat(result).bodyJson().extractingPath("$.id").isEqualTo("ana");
    assertThat(result).bodyJson().extractingPath("$.email").isEqualTo("ana@school.example");
    assertThat(result).bodyJson().extractingPath("$.role").isEqualTo("TEACHER");
    assertThat(result).bodyJson().extractingPath("$.is_active").isEqualTo(true);
    assertThat(result).bodyJson().extractingPath("$.can_substitute").isEqualTo(true);
    assertThat(result).bodyJson().extractingPath("$.has_schedule").isEqualTo(false);
    assertThat(result).bodyJson().extractingPath("$.photo_url").isNull();
    assertThat(auth.claims).containsEntry("uid-1", ANA);
  }

  @Test
  void loginWithoutTokenIsUnauthenticated() {
    MvcTestResult result = mvc.post().uri("/v1/session").exchange();

    assertProblem(result, HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED");
  }

  @Test
  void loginWithAnInvalidTokenIsUnauthenticated() {
    assertProblem(login("invalid"), HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED");
  }

  @Test
  void studentDomainIsBlockedAtLogin() {
    MvcTestResult result = login("uid-9|joao@students.school.example|");

    assertProblem(result, HttpStatus.FORBIDDEN, "EMAIL_DOMAIN_NOT_ALLOWED");
    assertThat(auth.deleted).contains("uid-9");
  }

  @Test
  void unauthorizedUserIsBlockedAtLogin() {
    assertProblem(
        login("uid-8|nobody@school.example|"), HttpStatus.FORBIDDEN, "USER_NOT_AUTHORIZED");
  }

  @Test
  void meReturnsTheLinkedActiveUser() {
    store.add(teacher("me1@school.example", "me1").login("uid-me1", null, NOW));

    MvcTestResult result = me("uid-me1|me1@school.example|me1");

    assertThat(result).hasStatusOk();
    assertThat(result).bodyJson().extractingPath("$.id").isEqualTo("me1");
  }

  @Test
  void withoutAnAcceptanceTheSessionAndMeAnswerNull() {
    store.add(teacher("na@school.example", "na").login("uid-na", null, NOW));

    assertThat(me("uid-na|na@school.example|na"))
        .bodyJson()
        .extractingPath("$.terms_acceptance")
        .isNull();
    assertThat(login("uid-na|na@school.example|na"))
        .bodyJson()
        .extractingPath("$.terms_acceptance")
        .isNull();
  }

  @Test
  void acceptingTheTermsAnswersTheCurrentUserAndTheNextReadsCarryIt() {
    store.add(teacher("ok@school.example", "ok").login("uid-ok", null, NOW));
    String token = "uid-ok|ok@school.example|ok";

    MvcTestResult result = acceptTerms(token, "{\"version\":\"1.0\"}");

    assertThat(result).hasStatusOk().hasContentType(MediaType.APPLICATION_JSON);
    assertThat(result).headers().hasValue("Cache-Control", "no-store");
    assertThat(result).bodyJson().extractingPath("$.id").isEqualTo("ok");
    assertAcceptance(result);
    assertAcceptance(me(token));
    assertAcceptance(login(token));
  }

  @Test
  void aVersionOutOfTheFormatIsAValidationError() {
    store.add(teacher("bad@school.example", "bad").login("uid-bad", null, NOW));

    MvcTestResult result = acceptTerms("uid-bad|bad@school.example|bad", "{\"version\":\"1/0\"}");

    assertProblem(result, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
    assertThat(result).bodyJson().extractingPath("$.errors[0].field").isEqualTo("version");
    assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("INVALID_FORMAT");
  }

  @Test
  void aMissingVersionIsAValidationError() {
    store.add(teacher("no@school.example", "no").login("uid-no", null, NOW));

    MvcTestResult result = acceptTerms("uid-no|no@school.example|no", "{}");

    assertProblem(result, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR");
    assertThat(result).bodyJson().extractingPath("$.errors[0].code").isEqualTo("REQUIRED");
  }

  @Test
  void acceptingTheTermsNeedsAToken() {
    MvcTestResult result =
        mvc.post()
            .uri("/v1/me/terms-acceptance")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"version\":\"1.0\"}")
            .exchange();

    assertProblem(result, HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED");
  }

  @Test
  void inactiveUserIsBlockedOnAnyCall() {
    store.add(
        teacher("off@school.example", "off")
            .login("uid-off", null, NOW)
            .withActive(false, new UserId("adm"), NOW));

    assertProblem(me("uid-off|off@school.example|off"), HttpStatus.FORBIDDEN, "USER_INACTIVE");
    assertProblem(
        mvc.get()
            .uri("/v1/anything")
            .header("Authorization", "Bearer uid-off|off@school.example|off")
            .exchange(),
        HttpStatus.FORBIDDEN,
        "USER_INACTIVE");
  }

  @Test
  void anAccountThatIsNotLinkedAnyMoreIsUnauthenticated() {
    store.add(teacher("old@school.example", "old").login("uid-new", null, NOW));

    assertProblem(me("uid-old|old@school.example|old"), HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED");
  }

  @Test
  void aRenamedGoogleAccountGetsALinkConflictOnMe() {
    store.add(teacher("ren@school.example", "ren").login("uid-ren", null, NOW));

    assertProblem(
        me("uid-ren|renamed@school.example|ren"), HttpStatus.CONFLICT, "ACCOUNT_LINK_CONFLICT");
  }

  @Test
  void meWithoutTokenIsUnauthenticated() {
    assertProblem(mvc.get().uri("/v1/me").exchange(), HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED");
  }

  @Test
  void unknownRouteOfAnActiveUserIsNotFound() {
    store.add(teacher("nf@school.example", "nf").login("uid-nf", null, NOW));

    MvcTestResult result =
        mvc.get()
            .uri("/v1/nothing-here")
            .header("Authorization", "Bearer uid-nf|nf@school.example|nf")
            .exchange();

    assertProblem(result, HttpStatus.NOT_FOUND, "NOT_FOUND");
  }

  private MvcTestResult login(String token) {
    return mvc.post().uri("/v1/session").header("Authorization", "Bearer " + token).exchange();
  }

  private MvcTestResult acceptTerms(String token, String body) {
    return mvc.post()
        .uri("/v1/me/terms-acceptance")
        .header("Authorization", "Bearer " + token)
        .contentType(MediaType.APPLICATION_JSON)
        .content(body)
        .exchange();
  }

  private static void assertAcceptance(MvcTestResult result) {
    assertThat(result).bodyJson().extractingPath("$.terms_acceptance.version").isEqualTo("1.0");
    assertThat(result)
        .bodyJson()
        .extractingPath("$.terms_acceptance.accepted_at")
        .isEqualTo("2026-10-14T11:30:00Z");
  }

  private MvcTestResult me(String token) {
    return mvc.get().uri("/v1/me").header("Authorization", "Bearer " + token).exchange();
  }

  private static void assertProblem(MvcTestResult result, HttpStatus status, String code) {
    assertThat(result).hasStatus(status).hasContentType(MediaType.APPLICATION_PROBLEM_JSON);
    assertThat(result).bodyJson().extractingPath("$.code").isEqualTo(code);
  }

  private static User teacher(String email) {
    return teacher(email, "ana");
  }

  private static User teacher(String email, String id) {
    return User.create(
        new UserId(id),
        "Ana",
        email(email),
        Role.TEACHER,
        true,
        new UserId("adm"),
        NOW.minusSeconds(60));
  }

  @TestConfiguration
  static class Fakes {

    @Bean
    Clock clock() {
      return Clock.fixed(NOW, ZoneId.of("UTC"));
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
    EmailDomainPolicy emailDomainPolicy() {
      return new EmailDomainPolicy(Set.of("school.example"), Set.of("students.school.example"));
    }

    @Bean
    IdTokenVerifier idTokenVerifier() {
      return token -> {
        String[] parts = token.split("\\|", -1);
        if (parts.length != 3) {
          throw new DomainException(ProblemCode.UNAUTHENTICATED, "test: invalid token");
        }
        return new VerifiedIdentity(
            parts[0], parts[1], true, "google.com", parts[2].isEmpty() ? null : parts[2], null);
      };
    }

    @Bean
    StartSession startSession(
        InMemoryIdentityStore store,
        RecordingIdentityProviderAdmin providerAdmin,
        EmailDomainPolicy policy) {
      return new StartSession(store, providerAdmin, policy, Clock.fixed(NOW, ZoneId.of("UTC")));
    }

    @Bean
    ResolveCurrentUser resolveCurrentUser(InMemoryIdentityStore store, EmailDomainPolicy policy) {
      return new ResolveCurrentUser(store, policy);
    }

    @Bean
    GetMe getMe(InMemoryIdentityStore store) {
      return new GetMe(store);
    }

    @Bean
    AcceptTerms acceptTerms(InMemoryIdentityStore store, Clock clock) {
      return new AcceptTerms(store, clock);
    }
  }
}
