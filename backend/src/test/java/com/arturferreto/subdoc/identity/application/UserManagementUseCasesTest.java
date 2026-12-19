package com.arturferreto.subdoc.identity.application;

import static com.arturferreto.subdoc.identity.domain.Emails.email;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arturferreto.subdoc.identity.application.CreateUser.NewUser;
import com.arturferreto.subdoc.identity.application.UpdateUser.UserPatch;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.Emails;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.User;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.maintenance.domain.MaintenanceTask;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;

class UserManagementUseCasesTest {

  private static final Instant CREATED = Instant.parse("2026-10-01T12:00:00Z");
  private static final Instant NOW = Instant.parse("2026-10-14T11:30:00Z");
  private static final Clock CLOCK = Clock.fixed(NOW, ZoneId.of("America/Sao_Paulo"));
  private static final UserId ROOT = new UserId("root");
  private static final CurrentUser ADMIN = new CurrentUser(ROOT, Role.ADMIN, "root@school.example");

  private final InMemoryIdentityStore store = new InMemoryIdentityStore();
  private final RecordingIdentityProviderAdmin auth = new RecordingIdentityProviderAdmin();
  private final List<UserId> removedDevices = new CopyOnWriteArrayList<>();
  private final RecordingDeactivationCascade cascade = new RecordingDeactivationCascade();
  private final List<UserId> cascaded = cascade.deactivated;

  private final CreateUser createUser = new CreateUser(store, Emails.POLICY, CLOCK);
  private final UpdateUser updateUser =
      new UpdateUser(store, auth, removedDevices::add, cascade, CLOCK);
  private final ResetUserAccess resetAccess =
      new ResetUserAccess(store, auth, removedDevices::add, CLOCK);

  @Test
  void anAdminAuthorizesATeacher() {
    User user =
        createUser.create(ADMIN, new NewUser(" Ana ", "Ana@School.Example", Role.TEACHER, null));

    assertThat(user.name()).isEqualTo("Ana");
    assertThat(user.email().value()).isEqualTo("ana@school.example");
    assertThat(user.active()).isTrue();
    assertThat(user.createdById()).isEqualTo(ROOT);
    assertThat(user.firebaseUid()).isNull();
    assertThat(user.version()).isEqualTo(1);
    assertThat(store.findUserIdByEmail("ana@school.example")).contains(user.id());
    assertThat(store.activeAdminCount()).isZero();
  }

  @Test
  void anActiveAdminIncrementsTheCounterAndAnInactiveOneDoesNot() {
    store.setActiveAdminCount(1);

    createUser.create(ADMIN, new NewUser("Bia", "bia@school.example", Role.ADMIN, true));
    createUser.create(ADMIN, new NewUser("Caio", "caio@school.example", Role.ADMIN, false));

    assertThat(store.activeAdminCount()).isEqualTo(2);
  }

  @Test
  void theEmailIsUnique() {
    createUser.create(ADMIN, new NewUser("Ana", "ana@school.example", Role.TEACHER, true));

    assertThatThrownBy(
            () ->
                createUser.create(
                    ADMIN, new NewUser("Ana 2", " ANA@school.example", Role.TEACHER, true)))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> assertThat(ex.code()).isEqualTo(ProblemCode.EMAIL_ALREADY_AUTHORIZED));
  }

  @Test
  void theStudentDomainCannotBeRegistered() {
    assertInvalid(
        () ->
            createUser.create(
                ADMIN, new NewUser("Joao", "joao@students.school.example", Role.TEACHER, true)),
        "email",
        FieldErrorCode.INVALID_EMAIL_DOMAIN);
    assertThat(store.authorizations()).isEmpty();
  }

  @Test
  void aListedStudentAddressCanBeRegisteredAndAnotherOfItsDomainCannot() {
    CreateUser withList = new CreateUser(store, Emails.WITH_LISTED_STUDENT, CLOCK);

    assertInvalid(
        () ->
            withList.create(
                ADMIN, new NewUser("Joao", "joao@students.school.example", Role.TEACHER, true)),
        "email",
        FieldErrorCode.INVALID_EMAIL_DOMAIN);
    User bia =
        withList.create(ADMIN, new NewUser("Bia", "Bia@Students.School.Example", Role.ADMIN, true));

    assertThat(bia.email().value()).isEqualTo("bia@students.school.example");
    assertThat(store.findUserIdByEmail("bia@students.school.example")).contains(bia.id());
  }

  @Test
  void nameAndRoleAreRequired() {
    assertInvalid(
        () -> createUser.create(ADMIN, new NewUser(" ", "ana@school.example", Role.TEACHER, true)),
        "name",
        FieldErrorCode.REQUIRED);
    assertInvalid(
        () -> createUser.create(ADMIN, new NewUser("Ana", "ana@school.example", null, true)),
        "role",
        FieldErrorCode.REQUIRED);
  }

  @Test
  void aRoleChangeAppliesAndMovesTheCounter() {
    store.setActiveAdminCount(1);
    User ana = store.add(teacher("ana"));

    User admin =
        updateUser.update(
            ADMIN, ana.id(), 1, patch(Optional.empty(), Optional.of(Role.ADMIN), null));

    assertThat(admin.role()).isEqualTo(Role.ADMIN);
    assertThat(admin.version()).isEqualTo(2);
    assertThat(admin.updatedById()).isEqualTo(ROOT);
    assertThat(store.findUser(ana.id())).contains(admin);
    assertThat(store.activeAdminCount()).isEqualTo(2);
  }

  @Test
  void theLastAdminCannotBeDemotedOrDeactivatedEvenByThemself() {
    store.setActiveAdminCount(1);
    User root = store.add(admin("root"));

    assertLastAdmin(
        () ->
            updateUser.update(
                ADMIN, root.id(), 1, patch(Optional.empty(), Optional.of(Role.TEACHER), null)));
    assertLastAdmin(
        () ->
            updateUser.update(
                ADMIN, root.id(), 1, patch(Optional.empty(), Optional.empty(), false)));
    assertThat(store.findUser(root.id())).contains(root);
    assertThat(store.activeAdminCount()).isEqualTo(1);
  }

  @Test
  void twoConcurrentDemotionsOfTheOnlyTwoAdminsLetExactlyOneThrough() throws Exception {
    store.setActiveAdminCount(2);
    User a = store.add(admin("a"));
    User b = store.add(admin("b"));
    CountDownLatch start = new CountDownLatch(1);
    List<Future<ProblemCode>> results = new ArrayList<>();

    try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
      for (User target : List.of(a, b)) {
        results.add(
            executor.submit(
                () -> {
                  start.await();
                  try {
                    updateUser.update(
                        ADMIN,
                        target.id(),
                        1,
                        patch(Optional.empty(), Optional.of(Role.TEACHER), null));
                    return null;
                  } catch (DomainException e) {
                    return e.code();
                  }
                }));
      }
      start.countDown();
    }

    List<ProblemCode> codes = new ArrayList<>();
    for (Future<ProblemCode> result : results) {
      codes.add(result.get());
    }
    assertThat(codes).containsExactlyInAnyOrder(null, ProblemCode.LAST_ADMIN);
    assertThat(store.activeAdminCount()).isEqualTo(1);
  }

  @Test
  void theVersionMustMatch() {
    User ana = store.add(teacher("ana"));

    assertThatThrownBy(
            () ->
                updateUser.update(
                    ADMIN, ana.id(), 7, patch(Optional.of("Ana B"), Optional.empty(), null)))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> assertThat(ex.code()).isEqualTo(ProblemCode.VERSION_MISMATCH));
  }

  @Test
  void anUnknownUserIsNotFound() {
    assertThatThrownBy(
            () ->
                updateUser.update(
                    ADMIN, new UserId("ghost"), 1, patch(Optional.of("X"), Optional.empty(), null)))
        .isInstanceOfSatisfying(
            DomainException.class, ex -> assertThat(ex.code()).isEqualTo(ProblemCode.NOT_FOUND));
  }

  @Test
  void deactivationRevokesTheSessionsRemovesTheDevicesAndRunsTheCascade() {
    User ana = store.add(teacher("ana").login("uid-ana", null, CREATED));

    User inactive =
        updateUser.update(ADMIN, ana.id(), 1, patch(Optional.empty(), Optional.empty(), false));

    assertThat(inactive.active()).isFalse();
    assertThat(auth.revoked).containsExactly("uid-ana");
    assertThat(removedDevices).containsExactly(ana.id());
    assertThat(cascaded).containsExactly(ana.id());
    assertThat(store.tasks())
        .singleElement()
        .satisfies(
            task -> {
              assertThat(task.type()).isEqualTo(MaintenanceTask.Type.DEACTIVATION_CASCADE);
              assertThat(task.userId()).isEqualTo(ana.id());
              assertThat(task.createdById()).isEqualTo(ADMIN.id());
            });
  }

  @Test
  void reactivatingAUserUndoesNoCascade() {
    User ana = store.add(teacher("ana"));
    updateUser.update(ADMIN, ana.id(), 1, patch(Optional.empty(), Optional.empty(), false));

    updateUser.update(ADMIN, ana.id(), 2, patch(Optional.empty(), Optional.empty(), true));

    assertThat(store.tasks()).hasSize(1);
    assertThat(cascaded).containsExactly(ana.id());
  }

  @Test
  void aCascadeThatFailsAfterTheCommitKeepsTheDeactivationAndItsTask() {
    User ana = store.add(teacher("ana"));
    cascade.failing = true;

    User inactive =
        updateUser.update(ADMIN, ana.id(), 1, patch(Optional.empty(), Optional.empty(), false));

    assertThat(inactive.active()).isFalse();
    assertThat(store.findUser(ana.id()).orElseThrow().active()).isFalse();
    assertThat(store.tasks())
        .singleElement()
        .extracting(MaintenanceTask::status)
        .isEqualTo(MaintenanceTask.Status.PENDING);
  }

  @Test
  void deactivatingAUserWhoNeverLoggedInHasNoSessionToRevoke() {
    User ana = store.add(teacher("ana"));

    updateUser.update(ADMIN, ana.id(), 1, patch(Optional.empty(), Optional.empty(), false));

    assertThat(auth.revoked).isEmpty();
    assertThat(cascaded).containsExactly(ana.id());
  }

  @Test
  void anEmptyPatchChangesNothing() {
    User ana = store.add(teacher("ana"));

    User same =
        updateUser.update(ADMIN, ana.id(), 1, patch(Optional.empty(), Optional.empty(), null));

    assertThat(same).isEqualTo(ana);
    assertThat(cascaded).isEmpty();
    assertThat(store.tasks()).isEmpty();
  }

  @Test
  void resetAccessUnlinksRevokesAndRemovesTheDevices() {
    User ana = store.add(teacher("ana").login("uid-old", null, CREATED));

    resetAccess.reset(ADMIN, ana.id(), 1);

    User reset = store.findUser(ana.id()).orElseThrow();
    assertThat(reset.firebaseUid()).isNull();
    assertThat(reset.version()).isEqualTo(2);
    assertThat(auth.revoked).containsExactly("uid-old");
    assertThat(removedDevices).containsExactly(ana.id());
  }

  @Test
  void anAdminCannotResetTheirOwnAccess() {
    store.add(admin("root").login("uid-root", null, CREATED));

    assertThatThrownBy(() -> resetAccess.reset(ADMIN, ROOT, 1))
        .isInstanceOfSatisfying(
            DomainException.class, ex -> assertThat(ex.code()).isEqualTo(ProblemCode.FORBIDDEN));
    assertThat(store.findUser(ROOT).orElseThrow().firebaseUid()).isEqualTo("uid-root");
  }

  @Test
  void resetAccessChecksTheVersionAndDoesNothingWhenNotLinked() {
    User ana = store.add(teacher("ana"));

    assertThatThrownBy(() -> resetAccess.reset(ADMIN, ana.id(), 3))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> assertThat(ex.code()).isEqualTo(ProblemCode.VERSION_MISMATCH));
    resetAccess.reset(ADMIN, ana.id(), 1);
    assertThat(store.findUser(ana.id())).contains(ana);
    assertThat(auth.revoked).isEmpty();
  }

  private static UserPatch patch(Optional<String> name, Optional<Role> role, Boolean active) {
    return new UserPatch(name, role, Optional.ofNullable(active));
  }

  private static User teacher(String id) {
    return User.create(
        new UserId(id),
        "Teacher " + id,
        email(id + "@school.example"),
        Role.TEACHER,
        true,
        ROOT,
        CREATED);
  }

  private static User admin(String id) {
    return User.create(
        new UserId(id),
        "Admin " + id,
        email(id + "@school.example"),
        Role.ADMIN,
        true,
        ROOT,
        CREATED);
  }

  private static void assertLastAdmin(org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(
            DomainException.class, ex -> assertThat(ex.code()).isEqualTo(ProblemCode.LAST_ADMIN));
  }

  private static void assertInvalid(
      org.assertj.core.api.ThrowableAssert.ThrowingCallable call,
      String field,
      FieldErrorCode code) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> {
              assertThat(ex.code()).isEqualTo(ProblemCode.VALIDATION_ERROR);
              assertThat(ex.violations())
                  .extracting(FieldViolation::field, FieldViolation::code)
                  .containsExactly(org.assertj.core.groups.Tuple.tuple(field, code));
            });
  }
}
