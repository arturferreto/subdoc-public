package com.arturferreto.subdoc.identity.application;

import com.arturferreto.subdoc.identity.application.port.IdentityProviderAdmin;
import com.arturferreto.subdoc.identity.domain.UserId;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

public class RecordingIdentityProviderAdmin implements IdentityProviderAdmin {

  public final Map<String, UserId> claims = new ConcurrentHashMap<>();
  public final List<String> deleted = new CopyOnWriteArrayList<>();
  public final List<String> revoked = new CopyOnWriteArrayList<>();
  private volatile boolean failDeletes;

  public void failDeletes() {
    failDeletes = true;
  }

  @Override
  public void setAppUserId(String uid, UserId userId) {
    claims.put(uid, userId);
  }

  @Override
  public void deleteAccount(String uid) {
    if (failDeletes) {
      throw new IllegalStateException("Auth is down");
    }
    deleted.add(uid);
  }

  @Override
  public void revokeSessions(String uid) {
    revoked.add(uid);
  }
}
