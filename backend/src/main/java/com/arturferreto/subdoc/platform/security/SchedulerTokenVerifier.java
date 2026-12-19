package com.arturferreto.subdoc.platform.security;

import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import com.google.api.client.json.webtoken.JsonWebSignature;
import com.google.api.client.json.webtoken.JsonWebToken;
import com.google.auth.oauth2.TokenVerifier;

public class SchedulerTokenVerifier {

  static final String GOOGLE_ISSUER = "https://accounts.google.com";

  private final TokenVerifier verifier;
  private final String audience;
  private final String invokerEmail;

  public SchedulerTokenVerifier(TokenVerifier verifier, String audience, String invokerEmail) {
    this.verifier = verifier;
    this.audience = audience;
    this.invokerEmail = invokerEmail;
  }

  void verify(String token) {
    if (isBlank(audience) || isBlank(invokerEmail)) {
      throw new DomainException(ProblemCode.FORBIDDEN, "The jobs are not configured");
    }
    JsonWebSignature signature;
    try {
      signature = verifier.verify(token);
    } catch (TokenVerifier.VerificationException | RuntimeException e) {
      throw new DomainException(ProblemCode.UNAUTHENTICATED, "Not a valid scheduler token");
    }
    JsonWebToken.Payload payload = signature.getPayload();
    if (!invokerEmail.equals(payload.get("email"))
        || !Boolean.TRUE.equals(payload.get("email_verified"))) {
      throw new DomainException(ProblemCode.FORBIDDEN, "Only the scheduler runs the jobs");
    }
  }

  private static boolean isBlank(String value) {
    return value == null || value.isBlank();
  }
}
