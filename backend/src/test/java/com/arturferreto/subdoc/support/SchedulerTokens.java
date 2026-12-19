package com.arturferreto.subdoc.support;

import com.arturferreto.subdoc.platform.security.SchedulerTokenVerifier;
import com.google.api.client.json.gson.GsonFactory;
import com.google.api.client.json.webtoken.JsonWebSignature;
import com.google.api.client.json.webtoken.JsonWebToken;
import com.google.auth.oauth2.TokenVerifier;
import java.io.IOException;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;

public final class SchedulerTokens {

  public static final String ISSUER = "https://accounts.google.com";
  public static final String AUDIENCE = "https://subdoc-api.example.run.app";
  public static final String INVOKER = "scheduler-invoker@project.iam.gserviceaccount.com";

  public static final KeyPair GOOGLE = keys();

  private SchedulerTokens() {}

  public static KeyPair keys() {
    try {
      KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
      generator.initialize(2048);
      return generator.generateKeyPair();
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }

  public static SchedulerTokenVerifier verifier(String invoker) {
    return verifier(AUDIENCE, invoker);
  }

  public static SchedulerTokenVerifier verifier(String audience, String invoker) {
    return new SchedulerTokenVerifier(
        TokenVerifier.newBuilder()
            .setPublicKey(GOOGLE.getPublic())
            .setIssuer(ISSUER)
            .setAudience(AUDIENCE)
            .build(),
        audience,
        invoker);
  }

  public static String token(
      KeyPair keys, String issuer, String audience, String email, Instant expires) {
    return token(keys, issuer, audience, email, expires, true);
  }

  public static String token(
      KeyPair keys,
      String issuer,
      String audience,
      String email,
      Instant expires,
      Boolean emailVerified) {
    JsonWebSignature.Header header = new JsonWebSignature.Header();
    header.setAlgorithm("RS256");
    header.setType("JWT");
    JsonWebToken.Payload payload = new JsonWebToken.Payload();
    payload.setIssuer(issuer);
    payload.setAudience(audience);
    payload.setIssuedAtTimeSeconds(expires.minus(Duration.ofHours(1)).getEpochSecond());
    payload.setExpirationTimeSeconds(expires.getEpochSecond());
    payload.set("email", email);
    if (emailVerified != null) {
      payload.set("email_verified", emailVerified);
    }
    try {
      return JsonWebSignature.signUsingRsaSha256(
          keys.getPrivate(), GsonFactory.getDefaultInstance(), header, payload);
    } catch (GeneralSecurityException | IOException e) {
      throw new IllegalStateException(e);
    }
  }

  public static String valid(String email) {
    return token(GOOGLE, ISSUER, AUDIENCE, email, Instant.now().plus(Duration.ofMinutes(50)));
  }
}
