package com.arturferreto.subdoc.identity.domain;

import java.util.Set;

public final class Emails {

  public static final EmailDomainPolicy POLICY =
      new EmailDomainPolicy(Set.of("school.example"), Set.of("students.school.example"));

  public static final EmailDomainPolicy WITH_LISTED_STUDENT =
      new EmailDomainPolicy(
          Set.of("school.example"),
          Set.of("students.school.example"),
          Set.of("bia@students.school.example"));

  private Emails() {}

  public static InstitutionalEmail email(String address) {
    return POLICY.requireAllowed(address);
  }
}
