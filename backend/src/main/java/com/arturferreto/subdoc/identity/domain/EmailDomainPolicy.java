package com.arturferreto.subdoc.identity.domain;

import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

public record EmailDomainPolicy(
    Set<String> allowedDomains, Set<String> blockedDomains, Set<String> allowedEmails) {

  private static final Pattern DOMAIN =
      Pattern.compile("[a-z0-9](?:[a-z0-9-]*[a-z0-9])?(?:\\.[a-z0-9](?:[a-z0-9-]*[a-z0-9])?)+");
  private static final int EMAIL_MAX_LENGTH = 254;
  private static final Pattern LOCAL_PART = Pattern.compile("[^\\s@/]+");

  public EmailDomainPolicy(Set<String> allowedDomains, Set<String> blockedDomains) {
    this(allowedDomains, blockedDomains, Set.of());
  }

  public EmailDomainPolicy {
    allowedDomains =
        allowedDomains == null
            ? Set.of()
            : allowedDomains.stream()
                .map(EmailDomainPolicy::requireDomain)
                .collect(Collectors.toUnmodifiableSet());
    if (allowedDomains.isEmpty()) {
      throw new IllegalArgumentException("At least one allowed e-mail domain is required");
    }
    blockedDomains =
        blockedDomains == null
            ? Set.of()
            : blockedDomains.stream()
                .map(EmailDomainPolicy::requireDomain)
                .collect(Collectors.toUnmodifiableSet());
    if (blockedDomains.stream().anyMatch(allowedDomains::contains)) {
      throw new IllegalArgumentException("An allowed e-mail domain is also blocked");
    }
    allowedEmails =
        allowedEmails == null
            ? Set.of()
            : allowedEmails.stream()
                .map(EmailDomainPolicy::requireEmail)
                .collect(Collectors.toUnmodifiableSet());
  }

  public boolean isAllowed(String email) {
    if (email == null) {
      return false;
    }
    String normalized = normalize(email);
    if (allowedEmails.contains(normalized)) {
      return true;
    }
    int at = normalized.lastIndexOf('@');
    if (at <= 0) {
      return false;
    }
    String local = normalized.substring(0, at);
    String domain = normalized.substring(at + 1);
    return LOCAL_PART.matcher(local).matches()
        && allowedDomains.contains(domain)
        && !blockedDomains.contains(domain);
  }

  public InstitutionalEmail requireAllowed(String email) {
    if (!isAllowed(email)) {
      throw new DomainException(
          ProblemCode.EMAIL_DOMAIN_NOT_ALLOWED, "The e-mail domain is not allowed");
    }
    return new InstitutionalEmail(normalize(email));
  }

  public InstitutionalEmail requireRegistrable(String email) {
    String normalized = email == null ? "" : normalize(email);
    if (normalized.isEmpty()) {
      throw DomainException.invalid("email", FieldErrorCode.REQUIRED, "The e-mail is required");
    }
    if (normalized.length() > EMAIL_MAX_LENGTH) {
      throw DomainException.invalid(
          "email", FieldErrorCode.MAX_LENGTH, "The e-mail must have at most 254 characters");
    }
    if (!isAddress(normalized)) {
      throw DomainException.invalid(
          "email", FieldErrorCode.INVALID_FORMAT, "The e-mail is not a valid address");
    }
    if (!isAllowed(normalized)) {
      throw DomainException.invalid(
          "email", FieldErrorCode.INVALID_EMAIL_DOMAIN, "The e-mail domain is not allowed");
    }
    return new InstitutionalEmail(normalized);
  }

  public static String normalize(String email) {
    return email.strip().toLowerCase(Locale.ROOT);
  }

  private static String requireDomain(String domain) {
    String normalized = domain == null ? "" : domain.strip().toLowerCase(Locale.ROOT);
    if (!DOMAIN.matcher(normalized).matches()) {
      throw new IllegalArgumentException("Invalid e-mail domain in the configuration");
    }
    return normalized;
  }

  private static String requireEmail(String email) {
    String normalized = email == null ? "" : normalize(email);
    if (!isAddress(normalized)) {
      throw new IllegalArgumentException("Invalid allowed e-mail in the configuration");
    }
    return normalized;
  }

  private static boolean isAddress(String normalized) {
    int at = normalized.lastIndexOf('@');
    return at > 0
        && LOCAL_PART.matcher(normalized.substring(0, at)).matches()
        && DOMAIN.matcher(normalized.substring(at + 1)).matches();
  }
}
