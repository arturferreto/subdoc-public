package com.arturferreto.subdoc.identity.application.port;

import com.arturferreto.subdoc.identity.domain.User;
import com.arturferreto.subdoc.identity.domain.UserId;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

public interface IdentityStore {

  Optional<User> findUser(UserId id);

  Optional<UserId> findUserIdByEmail(String email);

  List<User> findUsers();

  UserId newUserId();

  <T> T inTransaction(Function<IdentityTransaction, T> work);
}
