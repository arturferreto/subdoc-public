package com.arturferreto.subdoc.identity.domain;

import static com.arturferreto.subdoc.identity.domain.Emails.email;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class TermsAcceptanceTest {

  private static final Instant CREATED = Instant.parse("2026-10-01T12:00:00Z");
  private static final Instant ACCEPTED = Instant.parse("2026-11-06T15:00:00Z");
  private static final Instant LATER = Instant.parse("2026-11-07T15:00:00Z");
  private static final UserId ADMIN = new UserId("admin1");

  @Test
  void aCreatedUserHasNotAccepted() {
    assertThat(user().termsAcceptance()).isNull();
  }

  @Test
  void acceptingRecordsTheVersionAndTheDateAndNotTheAdminEditVersion() {
    User accepted = user().acceptTerms("1.0", ACCEPTED);

    assertThat(accepted.termsAcceptance()).isEqualTo(new TermsAcceptance("1.0", ACCEPTED));
    assertThat(accepted.version()).isEqualTo(1);
    assertThat(accepted.updatedAt()).isEqualTo(CREATED);
  }

  @Test
  void theDateKeepsWhatAnyLaterReadReturns() {
    User accepted = user().acceptTerms("1.0", Instant.parse("2026-11-06T15:00:00.123456789Z"));

    assertThat(accepted.termsAcceptance().acceptedAt())
        .isEqualTo(Instant.parse("2026-11-06T15:00:00.123Z"));
  }

  @Test
  void repeatingTheLastVersionChangesNothing() {
    User accepted = user().acceptTerms("1.0", ACCEPTED);

    assertThat(accepted.acceptTerms("1.0", LATER)).isSameAs(accepted);
  }

  @Test
  void anotherVersionBecomesTheLastEvenIfAcceptedBefore() {
    User again = user().acceptTerms("1.0", ACCEPTED).acceptTerms("1.1", ACCEPTED);

    assertThat(again.acceptTerms("1.0", LATER).termsAcceptance())
        .isEqualTo(new TermsAcceptance("1.0", LATER));
  }

  @Test
  void everyOtherChangeOfTheUserKeepsTheAcceptance() {
    User accepted = user().acceptTerms("1.0", ACCEPTED).login("uid", null, LATER);
    TermsAcceptance kept = accepted.termsAcceptance();

    assertThat(kept).isNotNull();
    assertThat(accepted.login("uid", "https://photo.example/1", LATER).termsAcceptance())
        .isEqualTo(kept);
    assertThat(
            accepted
                .edit(Optional.of("New Name"), Optional.empty(), Optional.empty(), ADMIN, LATER)
                .termsAcceptance())
        .isEqualTo(kept);
    assertThat(accepted.unlink(ADMIN, LATER).termsAcceptance()).isEqualTo(kept);
    assertThat(accepted.withActive(false, ADMIN, LATER).termsAcceptance()).isEqualTo(kept);
    assertThat(accepted.withRole(Role.ADMIN, ADMIN, LATER).termsAcceptance()).isEqualTo(kept);
    assertThat(accepted.withActiveScheduleCount(3).termsAcceptance()).isEqualTo(kept);
  }

  @ParameterizedTest
  @NullAndEmptySource
  void theVersionIsRequired(String version) {
    assertInvalid(version, FieldErrorCode.REQUIRED);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        " ",
        "1.0 ",
        "1/0",
        "versão",
        "123456789012345678901234567890123",
      })
  void aVersionOutOfTheFormatIsRefused(String version) {
    assertInvalid(version, FieldErrorCode.INVALID_FORMAT);
  }

  @ParameterizedTest
  @ValueSource(strings = {"1", "1.0", "2026-11-06", "v1_rc", "12345678901234567890123456789012"})
  void anyVersionInTheFormatIsAccepted(String version) {
    assertThat(user().acceptTerms(version, ACCEPTED).termsAcceptance().version())
        .isEqualTo(version);
  }

  private static void assertInvalid(String version, FieldErrorCode code) {
    assertThatThrownBy(() -> user().acceptTerms(version, ACCEPTED))
        .isInstanceOfSatisfying(
            DomainException.class,
            ex -> {
              assertThat(ex.violations()).hasSize(1);
              assertThat(ex.violations().getFirst().field()).isEqualTo("version");
              assertThat(ex.violations().getFirst().code()).isEqualTo(code);
            });
  }

  private static User user() {
    return User.create(
        new UserId("u1"), "Ana", email("ana@school.example"), Role.TEACHER, true, ADMIN, CREATED);
  }
}
