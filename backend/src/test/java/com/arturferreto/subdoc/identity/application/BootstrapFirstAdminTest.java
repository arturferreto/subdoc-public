package com.arturferreto.subdoc.identity.application;

import static com.arturferreto.subdoc.identity.domain.Emails.email;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arturferreto.subdoc.identity.application.BootstrapFirstAdmin.Outcome;
import com.arturferreto.subdoc.identity.domain.EmailDomainPolicy;
import com.arturferreto.subdoc.identity.domain.Emails;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.User;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Set;
import org.junit.jupiter.api.Test;

class BootstrapFirstAdminTest {

  private static final Instant NOW = Instant.parse("2026-10-14T11:30:00Z");

  private final InMemoryIdentityStore store = new InMemoryIdentityStore();
  private final BootstrapFirstAdmin bootstrap =
      new BootstrapFirstAdmin(
          store,
          new EmailDomainPolicy(Set.of("school.example"), Set.of("students.school.example")),
          Clock.fixed(NOW, ZoneId.of("America/Sao_Paulo")));

  @Test
  void createsTheFirstAdminWithoutCreator() {
    Outcome outcome = bootstrap.run(" Direcao@School.Example ", "Direção de Ensino");

    assertThat(outcome).isEqualTo(Outcome.CREATED);
    UserId id = store.findUserIdByEmail("direcao@school.example").orElseThrow();
    User admin = store.findUser(id).orElseThrow();
    assertThat(admin.role()).isEqualTo(Role.ADMIN);
    assertThat(admin.active()).isTrue();
    assertThat(admin.createdById()).isNull();
    assertThat(admin.email().value()).isEqualTo("direcao@school.example");
    assertThat(admin.name()).isEqualTo("Direção de Ensino");
    assertThat(store.activeAdminCount()).isEqualTo(1);
  }

  @Test
  void runningAgainDoesNothing() {
    bootstrap.run("direcao@school.example", "Direção");

    assertThat(bootstrap.run("other@school.example", "Other")).isEqualTo(Outcome.SKIPPED);

    assertThat(store.findUserIdByEmail("other@school.example")).isEmpty();
    assertThat(store.activeAdminCount()).isEqualTo(1);
  }

  @Test
  void promotesAnAlreadyAuthorizedUser() {
    UserId ana = new UserId("ana");
    store.add(
        User.create(
                ana, "Ana", email("ana@school.example"), Role.TEACHER, true, new UserId("x"), NOW)
            .withActive(false, new UserId("x"), NOW));

    assertThat(bootstrap.run("ana@school.example", "ignored")).isEqualTo(Outcome.PROMOTED);

    User promoted = store.findUser(ana).orElseThrow();
    assertThat(promoted.isActiveAdmin()).isTrue();
    assertThat(promoted.name()).isEqualTo("Ana");
    assertThat(store.activeAdminCount()).isEqualTo(1);
  }

  @Test
  void refusesAnEmailOutsideTheAllowedDomain() {
    assertThatThrownBy(() -> bootstrap.run("ana@students.school.example", "Ana"))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> assertThat(ex.code()).isEqualTo(ProblemCode.EMAIL_DOMAIN_NOT_ALLOWED));
    assertThat(store.activeAdminCount()).isZero();
  }

  @Test
  void aListedStudentAddressBecomesTheFirstAdminAndAnotherOfItsDomainDoesNot() {
    BootstrapFirstAdmin withList =
        new BootstrapFirstAdmin(
            store, Emails.WITH_LISTED_STUDENT, Clock.fixed(NOW, ZoneId.of("America/Sao_Paulo")));

    assertThatThrownBy(() -> withList.run("joao@students.school.example", "Joao"))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> assertThat(ex.code()).isEqualTo(ProblemCode.EMAIL_DOMAIN_NOT_ALLOWED));
    assertThat(withList.run("Bia@Students.School.Example", "Bia")).isEqualTo(Outcome.CREATED);

    UserId bia = store.findUserIdByEmail("bia@students.school.example").orElseThrow();
    assertThat(store.findUser(bia).orElseThrow().role()).isEqualTo(Role.ADMIN);
    assertThat(store.activeAdminCount()).isEqualTo(1);
  }
}
