package com.arturferreto.subdoc.identity.application;

import com.arturferreto.subdoc.identity.application.port.IdentityStore;
import com.arturferreto.subdoc.identity.domain.EmailDomainPolicy;
import com.arturferreto.subdoc.identity.domain.InstitutionalEmail;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.User;
import com.arturferreto.subdoc.identity.domain.UserId;
import java.time.Clock;
import java.time.Instant;
import java.util.Optional;

public class BootstrapFirstAdmin {

  public enum Outcome {
    CREATED,
    PROMOTED,
    SKIPPED
  }

  private final IdentityStore store;
  private final EmailDomainPolicy domainPolicy;
  private final Clock clock;

  public BootstrapFirstAdmin(IdentityStore store, EmailDomainPolicy domainPolicy, Clock clock) {
    this.store = store;
    this.domainPolicy = domainPolicy;
    this.clock = clock;
  }

  public Outcome run(String email, String name) {
    InstitutionalEmail normalized = domainPolicy.requireAllowed(email);
    UserId newId = store.newUserId();
    Instant now = clock.instant();
    return store.inTransaction(
        tx -> {
          long admins = tx.activeAdminCount();
          if (admins > 0) {
            return Outcome.SKIPPED;
          }
          Optional<User> existing = tx.userIdByEmail(normalized.value()).flatMap(tx::user);
          if (existing.isPresent()) {
            User user = existing.get();
            if (user.role() != Role.ADMIN) {
              user = user.withRole(Role.ADMIN, null, now);
            }
            if (!user.active()) {
              user = user.withActive(true, null, now);
            }
            tx.saveUser(user);
            tx.saveActiveAdminCount(1);
            return Outcome.PROMOTED;
          }
          User admin = User.create(newId, name, normalized, Role.ADMIN, true, null, now);
          tx.saveUser(admin);
          tx.createAuthorization(normalized.value(), newId, now);
          tx.saveActiveAdminCount(1);
          return Outcome.CREATED;
        });
  }
}
