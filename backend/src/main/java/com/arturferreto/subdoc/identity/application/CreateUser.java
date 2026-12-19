package com.arturferreto.subdoc.identity.application;

import com.arturferreto.subdoc.identity.application.port.IdentityStore;
import com.arturferreto.subdoc.identity.domain.ActiveAdminCount;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.EmailDomainPolicy;
import com.arturferreto.subdoc.identity.domain.InstitutionalEmail;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.User;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.Clock;
import java.time.Instant;

public class CreateUser {

  public record NewUser(String name, String email, Role role, Boolean active) {}

  private final IdentityStore store;
  private final EmailDomainPolicy domainPolicy;
  private final Clock clock;

  public CreateUser(IdentityStore store, EmailDomainPolicy domainPolicy, Clock clock) {
    this.store = store;
    this.domainPolicy = domainPolicy;
    this.clock = clock;
  }

  public User create(CurrentUser actor, NewUser request) {
    InstitutionalEmail email = domainPolicy.requireRegistrable(request.email());
    if (request.role() == null) {
      throw DomainException.invalid("role", FieldErrorCode.REQUIRED, "The role is required");
    }
    Instant now = clock.instant();
    User user =
        User.create(
            store.newUserId(),
            request.name(),
            email,
            request.role(),
            request.active() == null || request.active(),
            actor.id(),
            now);
    return store.inTransaction(
        tx -> {
          if (tx.userIdByEmail(email.value()).isPresent()) {
            throw new DomainException(
                ProblemCode.EMAIL_ALREADY_AUTHORIZED, "The e-mail is already authorized");
          }
          int delta = ActiveAdminCount.delta(null, user);
          long admins = delta != 0 ? tx.activeAdminCount() : 0;
          tx.saveUser(user);
          tx.createAuthorization(email.value(), user.id(), now);
          if (delta != 0) {
            tx.saveActiveAdminCount(admins + delta);
          }
          return user;
        });
  }
}
