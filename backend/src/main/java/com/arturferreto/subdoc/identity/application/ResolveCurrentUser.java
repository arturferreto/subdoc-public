package com.arturferreto.subdoc.identity.application;

import com.arturferreto.subdoc.identity.application.port.IdentityStore;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.EmailDomainPolicy;
import com.arturferreto.subdoc.identity.domain.User;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.identity.domain.VerifiedIdentity;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;

public class ResolveCurrentUser {

  private final IdentityStore store;
  private final EmailDomainPolicy domainPolicy;

  public ResolveCurrentUser(IdentityStore store, EmailDomainPolicy domainPolicy) {
    this.store = store;
    this.domainPolicy = domainPolicy;
  }

  public CurrentUser resolve(VerifiedIdentity identity) {
    identity.requireVerifiedGoogleAccount();
    String email = domainPolicy.requireAllowed(identity.email()).value();
    UserId userId =
        identity
            .appUserId()
            .or(() -> store.findUserIdByEmail(email))
            .orElseThrow(ResolveCurrentUser::notAuthorized);
    User user = store.findUser(userId).orElseThrow(ResolveCurrentUser::notAuthorized);
    return user.authorize(identity.uid(), email);
  }

  private static DomainException notAuthorized() {
    return new DomainException(ProblemCode.USER_NOT_AUTHORIZED, "The e-mail is not authorized");
  }
}
