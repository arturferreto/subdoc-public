package com.arturferreto.subdoc.identity.application;

import com.arturferreto.subdoc.identity.application.port.IdentityStore;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.User;
import java.time.Clock;
import java.time.Instant;

public class AcceptTerms {

  private final IdentityStore store;
  private final Clock clock;

  public AcceptTerms(IdentityStore store, Clock clock) {
    this.store = store;
    this.clock = clock;
  }

  public User accept(CurrentUser actor, String version) {
    Instant now = clock.instant();
    return store.inTransaction(
        tx -> {
          User user =
              tx.user(actor.id())
                  .orElseThrow(
                      () -> new IllegalStateException("Current user " + actor.id() + " vanished"));
          User accepted = user.acceptTerms(version, now);
          if (accepted != user) {
            tx.saveUser(accepted);
            tx.addTermsAcceptance(accepted.id(), accepted.termsAcceptance());
          }
          return accepted;
        });
  }
}
