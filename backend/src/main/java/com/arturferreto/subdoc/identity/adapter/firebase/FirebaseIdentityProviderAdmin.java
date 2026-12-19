package com.arturferreto.subdoc.identity.adapter.firebase;

import com.arturferreto.subdoc.identity.application.port.IdentityProviderAdmin;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.google.firebase.auth.AuthErrorCode;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
class FirebaseIdentityProviderAdmin implements IdentityProviderAdmin {

  private final FirebaseAuth auth;

  FirebaseIdentityProviderAdmin(FirebaseAuth auth) {
    this.auth = auth;
  }

  @Override
  public void setAppUserId(String uid, UserId userId) {
    try {
      auth.setCustomUserClaims(
          uid, Map.of(FirebaseIdTokenVerifier.APP_USER_ID_CLAIM, userId.value()));
    } catch (FirebaseAuthException e) {
      throw new IllegalStateException("Could not set the app_user_id claim", e);
    }
  }

  @Override
  public void deleteAccount(String uid) {
    try {
      auth.deleteUser(uid);
    } catch (FirebaseAuthException e) {
      if (e.getAuthErrorCode() != AuthErrorCode.USER_NOT_FOUND) {
        throw new IllegalStateException("Could not delete the Firebase account", e);
      }
    }
  }

  @Override
  public void revokeSessions(String uid) {
    try {
      auth.revokeRefreshTokens(uid);
    } catch (FirebaseAuthException e) {
      if (e.getAuthErrorCode() != AuthErrorCode.USER_NOT_FOUND) {
        throw new IllegalStateException("Could not revoke the refresh tokens", e);
      }
    }
  }
}
