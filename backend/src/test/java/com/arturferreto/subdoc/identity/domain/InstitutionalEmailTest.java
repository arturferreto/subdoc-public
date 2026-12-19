package com.arturferreto.subdoc.identity.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arturferreto.subdoc.shared.domain.DomainException;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import org.junit.jupiter.api.Test;

class InstitutionalEmailTest {

  @Test
  void onlyTheDomainPolicyCanCreateOne() {
    assertThat(InstitutionalEmail.class.getDeclaredConstructors())
        .allSatisfy(
            constructor -> assertThat(Modifier.isPublic(constructor.getModifiers())).isFalse());
    assertThat(
            Arrays.stream(InstitutionalEmail.class.getDeclaredMethods())
                .filter(method -> Modifier.isStatic(method.getModifiers()))
                .filter(method -> method.getReturnType() == InstitutionalEmail.class))
        .as("no static factory besides EmailDomainPolicy")
        .isEmpty();
  }

  @Test
  void aForeignDomainNeverBecomesAnInstitutionalEmail() {
    assertThatThrownBy(() -> Emails.POLICY.requireAllowed("eve@gmail.com"))
        .isInstanceOf(DomainException.class);
    assertThatThrownBy(() -> Emails.POLICY.requireRegistrable("eve@students.school.example"))
        .isInstanceOf(DomainException.class);
  }

  @Test
  void isNormalizedAndComparedByValue() {
    InstitutionalEmail email = Emails.POLICY.requireAllowed(" Ana@School.Example ");

    assertThat(email.value()).isEqualTo("ana@school.example");
    assertThat(email).isEqualTo(Emails.email("ana@school.example")).hasToString(email.value());
    assertThat(email).hasSameHashCodeAs(Emails.email("ANA@school.example"));
  }
}
