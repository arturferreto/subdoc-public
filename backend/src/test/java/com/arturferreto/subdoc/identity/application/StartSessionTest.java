package com.arturferreto.subdoc.identity.application;

import static com.arturferreto.subdoc.identity.domain.Emails.email;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arturferreto.subdoc.identity.domain.EmailDomainPolicy;
import com.arturferreto.subdoc.identity.domain.Emails;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.User;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.identity.domain.VerifiedIdentity;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Set;
import org.junit.jupiter.api.Test;

class StartSessionTest {

  private static final Instant CREATED = Instant.parse("2026-10-01T12:00:00Z");
  private static final Instant NOW = Instant.parse("2026-10-14T11:30:00Z");
  private static final UserId ANA = new UserId("ana");

  private final InMemoryIdentityStore store = new InMemoryIdentityStore();
  private final RecordingIdentityProviderAdmin auth = new RecordingIdentityProviderAdmin();
  private final StartSession startSession =
      new StartSession(
          store,
          auth,
          new EmailDomainPolicy(Set.of("school.example"), Set.of("students.school.example")),
          Clock.fixed(NOW, ZoneId.of("America/Sao_Paulo")));

  @Test
  void teacherDomainIsAllowedAndTheFirstLoginLinksTheAccount() {
    store.add(teacher(true));

    User user = startSession.start(google("uid-1", "Ana@School.Example", null));

    assertThat(user.id()).isEqualTo(ANA);
    assertThat(user.firebaseUid()).isEqualTo("uid-1");
    assertThat(user.lastLoginAt()).isEqualTo(NOW);
    assertThat(user.photoUrl()).isEqualTo("https://photo.example/ana.png");
    assertThat(store.findUser(ANA)).contains(user);
    assertThat(auth.claims).containsEntry("uid-1", ANA);
    assertThat(auth.deleted).isEmpty();
  }

  @Test
  void theClaimIsNotSetAgainWhenTheTokenAlreadyHasIt() {
    store.add(teacher(true).login("uid-1", null, CREATED));

    startSession.start(google("uid-1", "ana@school.example", "ana"));

    assertThat(auth.claims).isEmpty();
  }

  @Test
  void studentDomainIsBlockedAndTheAccountIsDeleted() {
    assertRefused(
        google("uid-9", "joao@students.school.example", null),
        ProblemCode.EMAIL_DOMAIN_NOT_ALLOWED);

    assertThat(auth.deleted).containsExactly("uid-9");
    assertThat(auth.claims).isEmpty();
  }

  @Test
  void aListedStudentAddressSignsInAndAnotherOfItsDomainDoesNot() {
    StartSession withList =
        new StartSession(
            store,
            auth,
            Emails.WITH_LISTED_STUDENT,
            Clock.fixed(NOW, ZoneId.of("America/Sao_Paulo")));
    UserId bia = new UserId("bia");
    store.add(
        User.create(
            bia,
            "Bia",
            Emails.WITH_LISTED_STUDENT.requireAllowed("bia@students.school.example"),
            Role.ADMIN,
            true,
            null,
            CREATED));

    assertThat(withList.start(google("uid-1", "Bia@Students.School.Example", null)).id())
        .isEqualTo(bia);
    assertThatThrownBy(() -> withList.start(google("uid-2", "joao@students.school.example", null)))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> assertThat(ex.code()).isEqualTo(ProblemCode.EMAIL_DOMAIN_NOT_ALLOWED));
    assertThat(auth.deleted).containsExactly("uid-2");
  }

  @Test
  void anotherDomainIsBlockedAndTheAccountIsDeleted() {
    assertRefused(google("uid-9", "ana@gmail.com", null), ProblemCode.EMAIL_DOMAIN_NOT_ALLOWED);

    assertThat(auth.deleted).containsExactly("uid-9");
  }

  @Test
  void unauthorizedUserIsBlockedAndTheAccountIsDeleted() {
    assertRefused(google("uid-9", "bia@school.example", null), ProblemCode.USER_NOT_AUTHORIZED);

    assertThat(auth.deleted).containsExactly("uid-9");
  }

  @Test
  void aFailedCleanupDoesNotChangeTheAnswer() {
    auth.failDeletes();

    assertRefused(google("uid-9", "bia@school.example", null), ProblemCode.USER_NOT_AUTHORIZED);
  }

  @Test
  void inactiveUserIsBlockedButKeepsTheAccount() {
    store.add(teacher(false));

    assertRefused(google("uid-1", "ana@school.example", null), ProblemCode.USER_INACTIVE);

    assertThat(auth.deleted).isEmpty();
    assertThat(store.findUser(ANA).orElseThrow().firebaseUid()).isNull();
  }

  @Test
  void anotherFirebaseAccountForTheSameEmailIsALinkConflict() {
    store.add(teacher(true).login("uid-1", null, CREATED));

    assertRefused(google("uid-2", "ana@school.example", null), ProblemCode.ACCOUNT_LINK_CONFLICT);

    assertThat(auth.deleted).isEmpty();
    assertThat(auth.claims).isEmpty();
    assertThat(store.findUser(ANA).orElseThrow().firebaseUid()).isEqualTo("uid-1");
  }

  @Test
  void anUnverifiedOrNonGoogleAccountIsUnauthenticatedAndKeepsTheAccount() {
    store.add(teacher(true));

    assertRefused(
        new VerifiedIdentity("uid-1", "ana@school.example", false, "google.com", null, null),
        ProblemCode.UNAUTHENTICATED);
    assertRefused(
        new VerifiedIdentity("uid-1", "ana@school.example", true, "password", null, null),
        ProblemCode.UNAUTHENTICATED);
    assertThat(auth.deleted).isEmpty();
  }

  private void assertRefused(VerifiedIdentity identity, ProblemCode code) {
    assertThatThrownBy(() -> startSession.start(identity))
        .isInstanceOfSatisfying(DomainException.class, ex -> assertThat(ex.code()).isEqualTo(code));
  }

  private static User teacher(boolean active) {
    User user =
        User.create(
            ANA,
            "Ana",
            email("ana@school.example"),
            Role.TEACHER,
            true,
            new UserId("adm"),
            CREATED);
    return active ? user : user.withActive(false, new UserId("adm"), CREATED);
  }

  private static VerifiedIdentity google(String uid, String email, String claim) {
    return new VerifiedIdentity(
        uid, email, true, "google.com", claim, "https://photo.example/ana.png");
  }
}
