package com.arturferreto.subdoc.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.util.Collections;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class EmailDomainPolicyTest {

  private final EmailDomainPolicy policy =
      new EmailDomainPolicy(Set.of("school.example"), Set.of("students.school.example"));

  @Test
  void acceptsTheTeacherDomainAndNormalizesCase() {
    assertThat(policy.requireAllowed("  Ana.Silva@School.EXAMPLE ").value())
        .isEqualTo("ana.silva@school.example");
    assertThat(policy.isAllowed("ana@school.example")).isTrue();
  }

  @Test
  void blocksTheStudentDomain() {
    assertThatThrownBy(() -> policy.requireAllowed("joao@students.school.example"))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> assertThat(ex.code()).isEqualTo(ProblemCode.EMAIL_DOMAIN_NOT_ALLOWED));
  }

  @Test
  void blocksAnySubdomainEvenWhenItIsNotListed() {
    assertThat(policy.isAllowed("joao@other.school.example")).isFalse();
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(
      strings = {
        "school.example",
        "@school.example",
        "ana@",
        "ana@evilschool.example",
        "ana@school.example.evil.test",
        "ana@school.example.",
        "ana@@school.example",
        "a@b@school.example",
        "ana silva@school.example",
        "ana/x@school.example",
        "ana@gmail.com"
      })
  void rejectsEverythingElse(String email) {
    assertThat(policy.isAllowed(email)).isFalse();
    assertThatThrownBy(() -> policy.requireAllowed(email))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> assertThat(ex.code()).isEqualTo(ProblemCode.EMAIL_DOMAIN_NOT_ALLOWED));
  }

  @Test
  void normalizesTheConfiguredDomains() {
    EmailDomainPolicy configured =
        new EmailDomainPolicy(Set.of(" School.Example "), Set.of(" Students.School.Example "));

    assertThat(configured.allowedDomains()).containsExactly("school.example");
    assertThat(configured.blockedDomains()).containsExactly("students.school.example");
    assertThat(configured.isAllowed("ana@SCHOOL.example")).isTrue();
  }

  @Test
  void refusesAConfigurationThatBlocksTheAllowedDomain() {
    assertThatThrownBy(
            () -> new EmailDomainPolicy(Set.of("school.example"), Set.of("SCHOOL.example")))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {" ", "@school.example", "school example", "school.example/x"})
  void refusesAnInvalidAllowedDomain(String domain) {
    assertThatThrownBy(() -> new EmailDomainPolicy(Collections.singleton(domain), Set.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void refusesAConfigurationWithoutAnAllowedDomain() {
    assertThatThrownBy(() -> new EmailDomainPolicy(Set.of(), Set.of()))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void aListedAddressEntersFromTheBlockedDomainAndNobodyElseOfIt() {
    EmailDomainPolicy production =
        new EmailDomainPolicy(
            Set.of("school.example"),
            Set.of("students.school.example"),
            Set.of(" Bia@Students.School.Example "));

    assertThat(production.allowedEmails()).containsExactly("bia@students.school.example");
    assertThat(production.requireAllowed("BIA@students.school.example").value())
        .isEqualTo("bia@students.school.example");
    assertThat(production.requireRegistrable("bia@students.school.example").value())
        .isEqualTo("bia@students.school.example");
    assertThat(production.isAllowed("joao@students.school.example")).isFalse();
    assertThat(production.isAllowed("bia@gmail.com")).isFalse();
    assertThat(production.isAllowed("ana@school.example")).isTrue();
  }

  @ParameterizedTest
  @NullAndEmptySource
  @ValueSource(strings = {" ", "students.school.example", "bia@", "@x.example", "bia@students"})
  void refusesAnInvalidAllowedAddress(String email) {
    assertThatThrownBy(
            () ->
                new EmailDomainPolicy(
                    Set.of("school.example"), Set.of(), Collections.singleton(email)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  void theDevProjectMayAllowTheStudentsDomainToo() {
    EmailDomainPolicy dev =
        new EmailDomainPolicy(Set.of("school.example", "students.school.example"), Set.of());

    assertThat(dev.isAllowed("ana@school.example")).isTrue();
    assertThat(dev.isAllowed("bia@students.school.example")).isTrue();
    assertThat(dev.isAllowed("cid@other.school.example")).isFalse();
    assertThat(dev.isAllowed("dan@gmail.com")).isFalse();
  }
}
