package com.arturferreto.subdoc.identity.application;

import com.arturferreto.subdoc.identity.application.UpdateUser.Users;
import com.arturferreto.subdoc.identity.application.port.DeviceRegistry;
import com.arturferreto.subdoc.identity.application.port.IdentityProviderAdmin;
import com.arturferreto.subdoc.identity.application.port.IdentityStore;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.User;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ResetUserAccess {

  private static final Logger log = LoggerFactory.getLogger(ResetUserAccess.class);

  private final IdentityStore store;
  private final AccessCleanup cleanup;
  private final Clock clock;

  public ResetUserAccess(
      IdentityStore store,
      IdentityProviderAdmin providerAdmin,
      DeviceRegistry devices,
      Clock clock) {
    this.store = store;
    this.cleanup = new AccessCleanup(providerAdmin, devices);
    this.clock = clock;
  }

  public void reset(CurrentUser actor, UserId id, long expectedVersion) {
    if (actor.id().equals(id)) {
      throw new DomainException(ProblemCode.FORBIDDEN, "An ADMIN cannot reset their own access");
    }
    Instant now = clock.instant();
    String oldUid =
        store.inTransaction(
            tx -> {
              User user = Users.require(tx.user(id), expectedVersion);
              if (user.firebaseUid() == null) {
                return null;
              }
              tx.saveUser(user.unlink(actor.id(), now));
              return user.firebaseUid();
            });
    if (oldUid == null) {
      return;
    }
    log.info("Access of user {} reset", id);
    cleanup.revokeAndRemoveDevices(id, oldUid);
  }
}
