package com.arturferreto.subdoc.identity.adapter.firebase;

import com.arturferreto.subdoc.identity.application.port.IdTokenVerifier;
import com.arturferreto.subdoc.identity.domain.VerifiedIdentity;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthException;
import com.google.firebase.auth.FirebaseToken;
import java.util.Map;
import org.springframework.stereotype.Component;

@Component
class FirebaseIdTokenVerifier implements IdTokenVerifier {

  static final String APP_USER_ID_CLAIM = "app_user_id";

  private final FirebaseAuth auth;

  FirebaseIdTokenVerifier(FirebaseAuth auth) {
    this.auth = auth;
  }

  @Override
  public VerifiedIdentity verify(String idToken) {
    FirebaseToken token;
    try {
      token = auth.verifyIdToken(idToken);
    } catch (FirebaseAuthException | IllegalArgumentException e) {
      throw new DomainException(ProblemCode.UNAUTHENTICATED, "Invalid or expired ID token");
    }
    Map<String, Object> claims = token.getClaims();
    return new VerifiedIdentity(
        token.getUid(),
        token.getEmail(),
        token.isEmailVerified(),
        signInProvider(claims),
        claims.get(APP_USER_ID_CLAIM) instanceof String id ? id : null,
        token.getPicture());
  }

  private static String signInProvider(Map<String, Object> claims) {
    return claims.get("firebase") instanceof Map<?, ?> firebase
            && firebase.get("sign_in_provider") instanceof String provider
        ? provider
        : null;
  }
}
