package com.arturferreto.subdoc.substitution.application;

import com.google.auth.oauth2.AccessToken;
import com.google.auth.oauth2.GoogleCredentials;
import java.io.IOException;
import java.lang.ProcessBuilder.Redirect;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

final class GcloudCredentials extends GoogleCredentials {

  @Override
  public AccessToken refreshAccessToken() throws IOException {
    String gcloud = System.getenv().getOrDefault("GCLOUD", "gcloud");
    Process process =
        new ProcessBuilder(gcloud, "config", "config-helper", "--format=json", "--min-expiry=15m")
            .redirectError(Redirect.INHERIT)
            .start();
    String json = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
    try {
      if (process.waitFor() != 0) {
        throw new IOException("gcloud config config-helper failed");
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IOException(e);
    }
    return token(json);
  }

  static AccessToken token(String configHelperJson) throws IOException {
    JsonNode credential =
        JsonMapper.builder().build().readTree(configHelperJson).path("credential");
    String token = credential.path("access_token").asString("");
    String expiry = credential.path("token_expiry").asString("");
    if (token.isEmpty() || expiry.isEmpty()) {
      throw new IOException("gcloud gave no access token with its expiry");
    }
    return new AccessToken(token, Date.from(Instant.parse(expiry)));
  }
}
