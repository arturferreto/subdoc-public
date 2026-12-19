package com.arturferreto.subdoc.identity.application;

import com.arturferreto.subdoc.identity.application.port.IdentityProviderAdmin;
import com.arturferreto.subdoc.identity.application.port.IdentityStore;
import com.arturferreto.subdoc.identity.domain.EmailDomainPolicy;
import com.arturferreto.subdoc.identity.domain.User;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.identity.domain.VerifiedIdentity;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.Clock;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class StartSession {

  private static final Logger log = LoggerFactory.getLogger(StartSession.class);

  private final IdentityStore store;
  private final IdentityProviderAdmin providerAdmin;
  private final EmailDomainPolicy domainPolicy;
  private final Clock clock;

  public StartSession(
      IdentityStore store,
      IdentityProviderAdmin providerAdmin,
      EmailDomainPolicy domainPolicy,
      Clock clock) {
    this.store = store;
    this.providerAdmin = providerAdmin;
    this.domainPolicy = domainPolicy;
    this.clock = clock;
  }

  public User start(VerifiedIdentity identity) {
    identity.requireVerifiedGoogleAccount();
    if (!domainPolicy.isAllowed(identity.email())) {
      deleteRefusedAccount(identity.uid());
      throw new DomainException(
          ProblemCode.EMAIL_DOMAIN_NOT_ALLOWED, "The e-mail domain is not allowed");
    }
    String email = EmailDomainPolicy.normalize(identity.email());
    UserId userId =
        store
            .findUserIdByEmail(email)
            .orElseThrow(
                () -> {
                  deleteRefusedAccount(identity.uid());
                  return new DomainException(
                      ProblemCode.USER_NOT_AUTHORIZED, "The e-mail is not authorized");
                });

    Instant now = clock.instant();
    User user =
        store.inTransaction(
            tx -> {
              User current =
                  tx.user(userId)
                      .orElseThrow(
                          () ->
                              new IllegalStateException(
                                  "Authorization " + userId + " has no user document"));
              User loggedIn = current.login(identity.uid(), identity.pictureUrl(), now);
              tx.saveUser(loggedIn);
              return loggedIn;
            });

    if (!identity.appUserId().map(userId::equals).orElse(false)) {
      providerAdmin.setAppUserId(identity.uid(), userId);
    }
    log.info("Session started for user {}", userId);
    return user;
  }

  private void deleteRefusedAccount(String uid) {
    try {
      providerAdmin.deleteAccount(uid);
    } catch (RuntimeException e) {
      log.warn("Could not delete the refused Firebase account", e);
    }
  }
}
