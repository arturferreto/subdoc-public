package com.arturferreto.subdoc.identity.application;

import com.arturferreto.subdoc.identity.application.port.IdentityStore;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.User;

public class GetMe {

  private final IdentityStore store;

  public GetMe(IdentityStore store) {
    this.store = store;
  }

  public User get(CurrentUser currentUser) {
    return store
        .findUser(currentUser.id())
        .orElseThrow(
            () -> new IllegalStateException("Current user " + currentUser.id() + " vanished"));
  }
}
