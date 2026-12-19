package com.arturferreto.subdoc.identity.domain;

import static com.arturferreto.subdoc.identity.domain.Emails.email;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class UserManagementTest {

  private static final Instant CREATED = Instant.parse("2026-10-01T12:00:00Z");
  private static final Instant NOW = Instant.parse("2026-10-14T11:30:00Z");
  private static final UserId ADM = new UserId("adm");

  private final EmailDomainPolicy policy =
      new EmailDomainPolicy(Set.of("school.example"), Set.of("students.school.example"));

  @Test
  void editChangesOnlyTheGivenFieldsAndBumpsTheVersionOnce() {
    User user = teacher().login("uid-1", "https://photo.example/a.png", CREATED);

    User edited =
        user.edit(Optional.of(" Ana Maria "), Optional.of(Role.ADMIN), Optional.empty(), ADM, NOW);

    assertThat(edited.name()).isEqualTo("Ana Maria");
    assertThat(edited.role()).isEqualTo(Role.ADMIN);
    assertThat(edited.active()).isTrue();
    assertThat(edited.email().value()).isEqualTo("ana@school.example");
    assertThat(edited.firebaseUid()).isEqualTo("uid-1");
    assertThat(edited.version()).isEqualTo(user.version() + 1);
    assertThat(edited.updatedAt()).isEqualTo(NOW);
    assertThat(edited.updatedById()).isEqualTo(ADM);
  }

  @Test
  void anEditThatChangesNothingKeepsTheVersion() {
    User user = teacher();

    User same =
        user.edit(Optional.of("Ana"), Optional.of(Role.TEACHER), Optional.of(true), ADM, NOW);

    assertThat(same).isEqualTo(user);
  }

  @Test
  void anInvalidNamePointsToTheNameField() {
    assertThatThrownBy(
            () -> teacher().edit(Optional.of(" "), Optional.empty(), Optional.empty(), ADM, NOW))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> {
              assertThat(ex.code()).isEqualTo(ProblemCode.VALIDATION_ERROR);
              assertThat(ex.violations())
                  .extracting(FieldViolation::field, FieldViolation::code)
                  .containsExactly(
                      org.assertj.core.groups.Tuple.tuple("name", FieldErrorCode.REQUIRED));
            });
    assertThatThrownBy(
            () ->
                teacher()
                    .edit(
                        Optional.of("a".repeat(121)), Optional.empty(), Optional.empty(), ADM, NOW))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex ->
                assertThat(ex.violations())
                    .extracting(FieldViolation::code)
                    .containsExactly(FieldErrorCode.MAX_LENGTH));
  }

  @Test
  void unlinkClearsTheFirebaseAccountAndBumpsTheVersion() {
    User linked = teacher().login("uid-1", null, CREATED);

    User unlinked = linked.unlink(ADM, NOW);

    assertThat(unlinked.firebaseUid()).isNull();
    assertThat(unlinked.version()).isEqualTo(linked.version() + 1);
    assertThat(unlinked.updatedById()).isEqualTo(ADM);
    assertThat(unlinked.login("uid-2", null, NOW).firebaseUid()).isEqualTo("uid-2");
  }

  @Test
  void demotingOrDeactivatingTheOnlyActiveAdminIsRefused() {
    User admin = admin("a1");

    assertLastAdmin(() -> ActiveAdminCount.next(1, admin, admin.withRole(Role.TEACHER, ADM, NOW)));
    assertLastAdmin(() -> ActiveAdminCount.next(1, admin, admin.withActive(false, ADM, NOW)));
  }

  @Test
  void demotingOneOfTwoAdminsDecrementsTheCounter() {
    User admin = admin("a1");

    assertThat(ActiveAdminCount.next(2, admin, admin.withRole(Role.TEACHER, ADM, NOW)))
        .isEqualTo(1);
  }

  @Test
  void promotingOrReactivatingAnAdminIncrementsTheCounter() {
    User teacher = teacher();
    User inactiveAdmin = admin("a2").withActive(false, ADM, NOW);

    assertThat(ActiveAdminCount.next(1, teacher, teacher.withRole(Role.ADMIN, ADM, NOW)))
        .isEqualTo(2);
    assertThat(ActiveAdminCount.next(1, inactiveAdmin, inactiveAdmin.withActive(true, ADM, NOW)))
        .isEqualTo(2);
  }

  @Test
  void changesThatDoNotTouchAnActiveAdminKeepTheCounter() {
    User teacher = teacher();
    User admin = admin("a1");

    assertThat(ActiveAdminCount.next(1, teacher, teacher.withActive(false, ADM, NOW))).isEqualTo(1);
    assertThat(
            ActiveAdminCount.next(
                1,
                admin,
                admin.edit(Optional.of("New"), Optional.empty(), Optional.empty(), ADM, NOW)))
        .isEqualTo(1);
    assertThat(ActiveAdminCount.delta(null, admin)).isEqualTo(1);
  }

  @Test
  void registrationAcceptsTheAllowedDomainAndNormalizes() {
    assertThat(policy.requireRegistrable(" Ana@School.Example ").value())
        .isEqualTo("ana@school.example");
  }

  @Test
  void registrationOfAnotherDomainPointsToTheEmailField() {
    assertViolation("joao@students.school.example", FieldErrorCode.INVALID_EMAIL_DOMAIN);
    assertViolation("ana@gmail.com", FieldErrorCode.INVALID_EMAIL_DOMAIN);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {"ana", "ana@", "@school.example", "a b@school.example", "a@b@school.example"})
  void registrationOfAMalformedEmailIsAFormatError(String email) {
    assertViolation(email, FieldErrorCode.INVALID_FORMAT);
  }

  @Test
  void registrationRequiresAnEmailOfAtMost254Characters() {
    assertViolation(" ", FieldErrorCode.REQUIRED);
    assertViolation(null, FieldErrorCode.REQUIRED);
    assertViolation("a".repeat(240) + "@school.example", FieldErrorCode.MAX_LENGTH);
  }

  private void assertViolation(String email, FieldErrorCode code) {
    assertThatThrownBy(() -> policy.requireRegistrable(email))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> {
              assertThat(ex.code()).isEqualTo(ProblemCode.VALIDATION_ERROR);
              assertThat(ex.violations())
                  .singleElement()
                  .satisfies(
                      v -> {
                        assertThat(v.field()).isEqualTo("email");
                        assertThat(v.code()).isEqualTo(code);
                      });
            });
  }

  private static void assertLastAdmin(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(
            DomainException.class, ex -> assertThat(ex.code()).isEqualTo(ProblemCode.LAST_ADMIN));
  }

  private static User teacher() {
    return User.create(
        new UserId("ana"), "Ana", email("ana@school.example"), Role.TEACHER, true, ADM, CREATED);
  }

  private static User admin(String id) {
    return User.create(
        new UserId(id), "Admin", email(id + "@school.example"), Role.ADMIN, true, ADM, CREATED);
  }
}
