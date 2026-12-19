package com.arturferreto.subdoc.identity.domain;

import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.util.Optional;

public record VerifiedIdentity(
    String uid,
    String email,
    boolean emailVerified,
    String signInProvider,
    String appUserIdClaim,
    String pictureUrl) {

  static final String GOOGLE_PROVIDER = "google.com";

  public void requireVerifiedGoogleAccount() {
    if (!GOOGLE_PROVIDER.equals(signInProvider) || !emailVerified || email == null) {
      throw new DomainException(
          ProblemCode.UNAUTHENTICATED, "Only verified Google accounts can sign in");
    }
  }

  public Optional<UserId> appUserId() {
    return UserId.parse(appUserIdClaim);
  }
}
