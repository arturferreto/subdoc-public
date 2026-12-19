package com.arturferreto.subdoc.identity.adapter.config;

import jakarta.validation.constraints.NotEmpty;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties("app.auth")
public record AuthProperties(
    @NotEmpty Set<String> allowedEmailDomains,
    Set<String> blockedEmailDomains,
    Set<String> allowedEmails) {

  public AuthProperties {
    allowedEmailDomains = allowedEmailDomains == null ? Set.of() : Set.copyOf(allowedEmailDomains);
    blockedEmailDomains = blockedEmailDomains == null ? Set.of() : Set.copyOf(blockedEmailDomains);
    allowedEmails = allowedEmails == null ? Set.of() : Set.copyOf(allowedEmails);
  }
}
