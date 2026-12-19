package com.arturferreto.subdoc.substitution.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.google.auth.oauth2.AccessToken;
import java.io.IOException;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class GcloudCredentialsTest {

  @Test
  void theTokenKeepsTheExpiryGcloudGives() throws IOException {
    AccessToken token =
        GcloudCredentials.token(
            """
            {"configuration": {"active_configuration": "default"},
             "credential": {"access_token": "ya29.abc", "token_expiry": "2026-10-16T14:40:07Z"}}
            """);

    assertThat(token.getTokenValue()).isEqualTo("ya29.abc");
    assertThat(token.getExpirationTime().toInstant())
        .isEqualTo(Instant.parse("2026-10-16T14:40:07Z"));
  }

  @Test
  void aCredentialWithoutTokenOrExpiryIsAnError() {
    assertThatThrownBy(() -> GcloudCredentials.token("{\"credential\": {\"access_token\": \"x\"}}"))
        .isInstanceOf(IOException.class);
    assertThatThrownBy(() -> GcloudCredentials.token("{\"configuration\": {}}"))
        .isInstanceOf(IOException.class);
  }
}
