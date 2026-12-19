package com.arturferreto.subdoc.identity.application;

import com.arturferreto.subdoc.identity.application.port.DeactivationCascade;
import com.arturferreto.subdoc.identity.application.port.DeviceRegistry;
import com.arturferreto.subdoc.identity.application.port.IdentityProviderAdmin;
import com.arturferreto.subdoc.identity.application.port.IdentityStore;
import com.arturferreto.subdoc.identity.domain.ActiveAdminCount;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.User;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.maintenance.domain.MaintenanceTask;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class UpdateUser {

  public record UserPatch(Optional<String> name, Optional<Role> role, Optional<Boolean> active) {}

  private static final Logger log = LoggerFactory.getLogger(UpdateUser.class);

  private final IdentityStore store;
  private final AccessCleanup cleanup;
  private final DeactivationCascade cascade;
  private final Clock clock;

  public UpdateUser(
      IdentityStore store,
      IdentityProviderAdmin providerAdmin,
      DeviceRegistry devices,
      DeactivationCascade cascade,
      Clock clock) {
    this.store = store;
    this.cleanup = new AccessCleanup(providerAdmin, devices);
    this.cascade = cascade;
    this.clock = clock;
  }

  public User update(CurrentUser actor, UserId id, long expectedVersion, UserPatch patch) {
    Instant now = clock.instant();
    Change change =
        store.inTransaction(
            tx -> {
              User before = Users.require(tx.user(id), expectedVersion);
              User after = before.edit(patch.name(), patch.role(), patch.active(), actor.id(), now);
              if (ActiveAdminCount.delta(before, after) != 0) {
                tx.saveActiveAdminCount(
                    ActiveAdminCount.next(tx.activeAdminCount(), before, after));
              }
              if (!after.equals(before)) {
                tx.saveUser(after);
              }
              MaintenanceTask task = null;
              if (before.active() && !after.active()) {
                task = MaintenanceTask.cascade(id, actor.id(), now);
                tx.add(task);
              }
              return new Change(after, task);
            });
    if (change.cascade() != null) {
      afterDeactivation(change.user(), change.cascade());
    }
    return change.user();
  }

  private void afterDeactivation(User user, MaintenanceTask cascadeTask) {
    log.info("User {} deactivated", user.id());
    cleanup.revokeAndRemoveDevices(user.id(), user.firebaseUid());
    try {
      cascade.process(cascadeTask);
    } catch (RuntimeException e) {
      log.error("Cascade task {} stays PENDING after an error", cascadeTask.id(), e);
    }
  }

  private record Change(User user, MaintenanceTask cascade) {}

  static final class Users {

    private Users() {}

    static User require(Optional<User> user, long expectedVersion) {
      User found =
          user.orElseThrow(
              () -> new DomainException(ProblemCode.NOT_FOUND, "The user does not exist"));
      if (found.version() != expectedVersion) {
        throw new DomainException(
            ProblemCode.VERSION_MISMATCH, "The user changed since it was read");
      }
      return found;
    }
  }
}
