package com.arturferreto.subdoc.identity.application.port;

import com.arturferreto.subdoc.identity.domain.UserId;

public interface IdentityProviderAdmin {

  void setAppUserId(String uid, UserId userId);

  void deleteAccount(String uid);

  void revokeSessions(String uid);
}
