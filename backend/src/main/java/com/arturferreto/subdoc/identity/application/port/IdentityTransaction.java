package com.arturferreto.subdoc.identity.application.port;

import com.arturferreto.subdoc.identity.domain.TermsAcceptance;
import com.arturferreto.subdoc.identity.domain.User;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.maintenance.domain.MaintenanceTask;
import java.time.Instant;
import java.util.Optional;

public interface IdentityTransaction {

  Optional<User> user(UserId id);

  Optional<UserId> userIdByEmail(String email);

  long activeAdminCount();

  void saveUser(User user);

  void createAuthorization(String email, UserId userId, Instant createdAt);

  void saveActiveAdminCount(long count);

  void addTermsAcceptance(UserId id, TermsAcceptance acceptance);

  void add(MaintenanceTask task);
}
