package com.arturferreto.subdoc.identity.domain;

import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.regex.Pattern;

public record TermsAcceptance(String version, Instant acceptedAt) {

  private static final Pattern VERSION = Pattern.compile("[0-9A-Za-z._-]{1,32}");

  static TermsAcceptance of(String version, Instant now) {
    if (version == null || version.isEmpty()) {
      throw DomainException.invalid("version", FieldErrorCode.REQUIRED, "version is required");
    }
    if (!VERSION.matcher(version).matches()) {
      throw DomainException.invalid(
          "version", FieldErrorCode.INVALID_FORMAT, "Up to 32 letters, digits, '.', '_' or '-'");
    }
    return new TermsAcceptance(version, now.truncatedTo(ChronoUnit.MILLIS));
  }
}
