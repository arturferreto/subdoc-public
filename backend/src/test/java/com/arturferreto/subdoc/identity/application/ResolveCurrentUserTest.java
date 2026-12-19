package com.arturferreto.subdoc.identity.application;

import static com.arturferreto.subdoc.identity.domain.Emails.email;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.EmailDomainPolicy;
import com.arturferreto.subdoc.identity.domain.Emails;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.User;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.identity.domain.VerifiedIdentity;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.Instant;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ResolveCurrentUserTest {

  private static final Instant CREATED = Instant.parse("2026-10-01T12:00:00Z");
  private static final UserId ANA = new UserId("ana");
  private static final UserId ADM = new UserId("adm");

  private final InMemoryIdentityStore store = new InMemoryIdentityStore();
  private final ResolveCurrentUser resolver =
      new ResolveCurrentUser(
          store,
          new EmailDomainPolicy(Set.of("school.example"), Set.of("students.school.example")));

  @Test
  void resolvesTheUserOfTheClaimWithTheRoleFromTheDatabase() {
    store.add(linkedTeacher().withRole(Role.ADMIN, ADM, CREATED));

    CurrentUser current = resolver.resolve(google("uid-1", "ana@school.example", "ana"));

    assertThat(current).isEqualTo(new CurrentUser(ANA, Role.ADMIN, "ana@school.example"));
  }

  @Test
  void findsTheUserByEmailBeforeTheTokenHasTheClaim() {
    store.add(linkedTeacher());

    CurrentUser current = resolver.resolve(google("uid-1", "ANA@school.example", null));

    assertThat(current.id()).isEqualTo(ANA);
  }

  @Test
  void inactiveUserIsBlockedOnAnyCall() {
    store.add(linkedTeacher().withActive(false, ADM, CREATED));

    assertRefused(google("uid-1", "ana@school.example", "ana"), ProblemCode.USER_INACTIVE);
  }

  @Test
  void studentDomainIsBlocked() {
    assertRefused(
        google("uid-9", "joao@students.school.example", null),
        ProblemCode.EMAIL_DOMAIN_NOT_ALLOWED);
  }

  @Test
  void aListedStudentAddressIsResolvedAndAnotherOfItsDomainIsBlocked() {
    ResolveCurrentUser withList = new ResolveCurrentUser(store, Emails.WITH_LISTED_STUDENT);
    UserId bia = new UserId("bia");
    store.add(
        User.create(
                bia,
                "Bia",
                Emails.WITH_LISTED_STUDENT.requireAllowed("bia@students.school.example"),
                Role.ADMIN,
                true,
                null,
                CREATED)
            .login("uid-2", null, CREATED));

    assertThat(withList.resolve(google("uid-2", "bia@students.school.example", "bia")))
        .isEqualTo(new CurrentUser(bia, Role.ADMIN, "bia@students.school.example"));
    assertThatThrownBy(
            () -> withList.resolve(google("uid-9", "joao@students.school.example", null)))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> assertThat(ex.code()).isEqualTo(ProblemCode.EMAIL_DOMAIN_NOT_ALLOWED));
  }

  @Test
  void unknownUserIsNotAuthorized() {
    assertRefused(google("uid-9", "bia@school.example", null), ProblemCode.USER_NOT_AUTHORIZED);
    assertRefused(google("uid-9", "bia@school.example", "ghost"), ProblemCode.USER_NOT_AUTHORIZED);
  }

  @Test
  void anAccountThatIsNotLinkedIsUnauthenticated() {
    store.add(linkedTeacher());

    assertRefused(google("uid-2", "ana@school.example", "ana"), ProblemCode.UNAUTHENTICATED);
  }

  @Test
  void aRenamedGoogleAccountIsALinkConflictEvenWithTheClaim() {
    store.add(linkedTeacher());

    assertRefused(
        google("uid-1", "ana.silva@school.example", "ana"), ProblemCode.ACCOUNT_LINK_CONFLICT);
  }

  private void assertRefused(VerifiedIdentity identity, ProblemCode code) {
    assertThatThrownBy(() -> resolver.resolve(identity))
        .isInstanceOfSatisfying(DomainException.class, ex -> assertThat(ex.code()).isEqualTo(code));
  }

  private static User linkedTeacher() {
    return User.create(ANA, "Ana", email("ana@school.example"), Role.TEACHER, true, ADM, CREATED)
        .login("uid-1", null, CREATED);
  }

  private static VerifiedIdentity google(String uid, String email, String claim) {
    return new VerifiedIdentity(uid, email, true, "google.com", claim, null);
  }
}
