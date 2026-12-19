package com.arturferreto.subdoc.identity.domain;

import static com.arturferreto.subdoc.identity.domain.Emails.email;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class UserTest {

  private static final Instant CREATED = Instant.parse("2026-10-01T12:00:00Z");
  private static final Instant NOW = Instant.parse("2026-10-14T11:30:00Z");
  private static final UserId ID = new UserId("u1");
  private static final UserId ADMIN_ID = new UserId("admin1");

  @Test
  void createdUserIsNotLinkedYetAndStartsAtVersionOne() {
    User user =
        User.create(
            ID, "  Ana Silva ", email("ana@school.example"), Role.TEACHER, true, ADMIN_ID, CREATED);

    assertThat(user.name()).isEqualTo("Ana Silva");
    assertThat(user.firebaseUid()).isNull();
    assertThat(user.lastLoginAt()).isNull();
    assertThat(user.createdById()).isEqualTo(ADMIN_ID);
    assertThat(user.updatedById()).isEqualTo(ADMIN_ID);
    assertThat(user.createdAt()).isEqualTo(CREATED);
    assertThat(user.updatedAt()).isEqualTo(CREATED);
    assertThat(user.version()).isEqualTo(1);
    assertThat(user.activeScheduleCount()).isZero();
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {"   "})
  void nameIsRequired(String name) {
    assertThatThrownBy(() -> teacher(name))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> assertThat(ex.code()).isEqualTo(ProblemCode.VALIDATION_ERROR));
  }

  @Test
  void nameHasAtMost120CodePoints() {
    String accented = "é".repeat(120);
    assertThat(teacher(accented).name()).isEqualTo(accented);
    String emoji = new String(Character.toChars(0x1F600)).repeat(120);
    assertThat(teacher(emoji).name()).isEqualTo(emoji);

    assertThatThrownBy(() -> teacher("a".repeat(121))).isInstanceOf(DomainException.class);
  }

  @Test
  void firstLoginLinksTheFirebaseAccountWithoutChangingTheVersion() {
    User user = teacher("Ana").login("uid-1", "https://photo.example/ana.png", NOW);

    assertThat(user.firebaseUid()).isEqualTo("uid-1");
    assertThat(user.photoUrl()).isEqualTo("https://photo.example/ana.png");
    assertThat(user.lastLoginAt()).isEqualTo(NOW);
    assertThat(user.version()).isEqualTo(1);
    assertThat(user.updatedAt()).isEqualTo(CREATED);
  }

  @Test
  void laterLoginWithTheSameAccountKeepsThePhotoWhenGoogleSendsNone() {
    User linked = teacher("Ana").login("uid-1", "https://photo.example/ana.png", CREATED);

    User again = linked.login("uid-1", null, NOW);

    assertThat(again.photoUrl()).isEqualTo("https://photo.example/ana.png");
    assertThat(again.lastLoginAt()).isEqualTo(NOW);
  }

  @Test
  void loginWithAnotherFirebaseAccountIsALinkConflict() {
    User linked = teacher("Ana").login("uid-1", null, CREATED);

    assertThatThrownBy(() -> linked.login("uid-2", null, NOW))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> assertThat(ex.code()).isEqualTo(ProblemCode.ACCOUNT_LINK_CONFLICT));
  }

  @Test
  void inactiveUserCannotLogIn() {
    User inactive = teacher("Ana").withActive(false, ADMIN_ID, NOW);

    assertThatThrownBy(() -> inactive.login("uid-1", null, NOW))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> assertThat(ex.code()).isEqualTo(ProblemCode.USER_INACTIVE));
  }

  @Test
  void authorizesTheLinkedAccountWithTheRoleFromTheDatabase() {
    User admin =
        User.create(ID, "Bia", email("bia@school.example"), Role.ADMIN, true, null, CREATED)
            .login("uid-1", null, NOW);

    CurrentUser current = admin.authorize("uid-1", "bia@school.example");

    assertThat(current).isEqualTo(new CurrentUser(ID, Role.ADMIN, "bia@school.example"));
    assertThat(current.isAdmin()).isTrue();
  }

  @Test
  void inactiveUserIsRefusedOnEveryCall() {
    User inactive = teacher("Ana").login("uid-1", null, CREATED).withActive(false, ADMIN_ID, NOW);

    assertThatThrownBy(() -> inactive.authorize("uid-1", "ana@school.example"))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> assertThat(ex.code()).isEqualTo(ProblemCode.USER_INACTIVE));
  }

  @Test
  void anAccountThatIsNotTheLinkedOneIsUnauthenticated() {
    User notLinked = teacher("Ana");
    User linked = notLinked.login("uid-1", null, CREATED);

    assertThatThrownBy(() -> notLinked.authorize("uid-1", "ana@school.example"))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> assertThat(ex.code()).isEqualTo(ProblemCode.UNAUTHENTICATED));
    assertThatThrownBy(() -> linked.authorize("uid-2", "ana@school.example"))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> assertThat(ex.code()).isEqualTo(ProblemCode.UNAUTHENTICATED));
  }

  @Test
  void aLinkedAccountRenamedInGoogleIsALinkConflict() {
    User linked = teacher("Ana").login("uid-1", null, CREATED);

    assertThatThrownBy(() -> linked.authorize("uid-1", "ana.silva@school.example"))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> assertThat(ex.code()).isEqualTo(ProblemCode.ACCOUNT_LINK_CONFLICT));
  }

  @Test
  void eligibilityFollowsRoleScheduleAndActiveFlag() {
    User teacher = teacher("Ana");
    User admin =
        User.create(ID, "Bia", email("bia@school.example"), Role.ADMIN, true, null, CREATED);
    User adminWithSchedule = admin.withActiveScheduleCount(2);

    assertThat(teacher.hasSchedule()).isFalse();
    assertThat(teacher.canSubstitute()).isTrue();
    assertThat(admin.canSubstitute()).isFalse();
    assertThat(adminWithSchedule.hasSchedule()).isTrue();
    assertThat(adminWithSchedule.canSubstitute()).isTrue();
    assertThat(teacher.withActive(false, ADMIN_ID, NOW).canSubstitute()).isFalse();
    assertThat(adminWithSchedule.withActive(false, ADMIN_ID, NOW).canSubstitute()).isFalse();
  }

  @Test
  void activeAdminIsOnlyAnActiveUserWithTheAdminRole() {
    User admin =
        User.create(ID, "Bia", email("bia@school.example"), Role.ADMIN, true, null, CREATED);

    assertThat(admin.isActiveAdmin()).isTrue();
    assertThat(admin.withActive(false, ADMIN_ID, NOW).isActiveAdmin()).isFalse();
    assertThat(teacher("Ana").isActiveAdmin()).isFalse();
  }

  @Test
  void deactivationBumpsTheVersionAndRecordsWhoDidIt() {
    User user = teacher("Ana").withActive(false, ADMIN_ID, NOW);

    assertThat(user.active()).isFalse();
    assertThat(user.version()).isEqualTo(2);
    assertThat(user.updatedAt()).isEqualTo(NOW);
    assertThat(user.updatedById()).isEqualTo(ADMIN_ID);
  }

  @Test
  void roleChangeBumpsTheVersionAndKeepsTheLink() {
    User user = teacher("Ana").login("uid-1", null, CREATED).withRole(Role.ADMIN, ADMIN_ID, NOW);

    assertThat(user.role()).isEqualTo(Role.ADMIN);
    assertThat(user.firebaseUid()).isEqualTo("uid-1");
    assertThat(user.version()).isEqualTo(2);
    assertThat(user.updatedAt()).isEqualTo(NOW);
    assertThat(user.updatedById()).isEqualTo(ADMIN_ID);
  }

  private static User teacher(String name) {
    return User.create(
        ID, name, email("ana@school.example"), Role.TEACHER, true, ADMIN_ID, CREATED);
  }
}
