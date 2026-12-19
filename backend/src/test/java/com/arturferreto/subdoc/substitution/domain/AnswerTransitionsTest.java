package com.arturferreto.subdoc.substitution.domain;

import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.ADMIN;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CAMPUS;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CHEMISTRY_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.JOAO;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M1;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MARIA;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.NOW;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.WEDNESDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.inStatus;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.pending;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.Instant;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class AnswerTransitionsTest {

  private static final Instant BEFORE_THE_LESSON = Instant.parse("2026-10-14T11:00:00Z");

  private static final Instant AT_THE_START = Instant.parse("2026-10-14T11:20:00Z");
  private static final Person CID = new Person(new UserId("cid"), "Cid");

  private final Substitution waiting =
      inStatus(
          pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, M1),
          SubstitutionStatus.WAITING_CONFIRMATION,
          MARIA);
  private final Substitution confirmed =
      inStatus(
          pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, M1), SubstitutionStatus.CONFIRMED, MARIA);

  private static void assertCode(ThrowingCallable call, ProblemCode code) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(DomainException.class, ex -> assertThat(ex.code()).isEqualTo(code));
  }

  @Test
  void row14TheDesignatedSubstituteAcceptsAndEveryEntryIsConfirmed() {
    Substitution accepted = waiting.accept(MARIA, false, NOW);

    assertThat(accepted.status()).isEqualTo(SubstitutionStatus.CONFIRMED);
    assertThat(accepted.confirmation()).isEqualTo(new Confirmation(NOW, MARIA));
    assertThat(accepted.lockEntries()).allMatch(LockEntry::confirmed);
    assertThat(accepted.readerIds()).isEqualTo(accepted.participantIds());
    assertThat(SubstitutionEvent.accepted(waiting, accepted).actingForId()).isNull();
  }

  @Test
  void row14AnAdminAcceptsOnBehalfAndAnyoneElseIsRefused() {
    Substitution accepted = waiting.accept(ADMIN, true, NOW);

    assertThat(accepted.confirmation().by()).isEqualTo(ADMIN);
    assertThat(SubstitutionEvent.accepted(waiting, accepted).actingForId()).isEqualTo(MARIA.id());
    assertCode(() -> waiting.accept(JOAO, false, NOW), ProblemCode.NOT_DESIGNATED_SUBSTITUTE);
    assertCode(() -> confirmed.accept(MARIA, false, NOW), ProblemCode.INVALID_STATUS_TRANSITION);
    assertThat(waiting.canAnswer(MARIA.id(), false)).isTrue();
    assertThat(waiting.canAnswer(ADMIN.id(), true)).isTrue();
    assertThat(waiting.canAnswer(JOAO.id(), false)).isFalse();
  }

  @Test
  void row15ADeclineNeedsAReasonAndGoesBackToPendingSubstitute() {
    Released released = waiting.decline(MARIA, false, " Tenho reunião ", NOW);

    assertThat(released.substitution().status()).isEqualTo(SubstitutionStatus.PENDING_SUBSTITUTE);
    assertThat(released.substitution().substitute()).isNull();
    assertThat(released.release().reason()).isEqualTo("Tenho reunião");
    assertThat(released.release().actedBy()).isNull();
    assertThat(released.release().readerIds()).containsExactly(JOAO.id(), MARIA.id());
    assertThat(released.release().readableBy(CID.id(), false)).isFalse();
    assertThat(released.release().readableBy(CID.id(), true)).isTrue();
    assertThat(released.substitution().readerIds()).containsExactly(JOAO.id());
    assertCode(() -> waiting.decline(MARIA, false, " ", NOW), ProblemCode.VALIDATION_ERROR);
    assertCode(
        () -> confirmed.decline(MARIA, false, "x", NOW), ProblemCode.INVALID_STATUS_TRANSITION);
  }

  @Test
  void row15AnAdminDeclinesOnBehalf() {
    Released released = waiting.decline(ADMIN, true, "Ela avisou por telefone", NOW);

    assertThat(released.release().actedBy()).isEqualTo(ADMIN);
    SubstitutionEvent event = SubstitutionEvent.released(waiting, released);
    assertThat(event.type()).isEqualTo(SubstitutionEventType.SUBSTITUTE_DECLINED);
    assertThat(event.actingForId()).isEqualTo(MARIA.id());
    assertThat(event.metadata()).containsEntry("reason", "Ela avisou por telefone");
  }

  @Test
  void row16OnlyTheSubstituteWithdrawsFromAConfirmedOneBeforeTheFirstTimeSlot() {
    Released released = confirmed.withdraw(MARIA, "Fiquei doente", BEFORE_THE_LESSON, CAMPUS);

    assertThat(released.substitution().status()).isEqualTo(SubstitutionStatus.PENDING_SUBSTITUTE);
    assertThat(released.release().kind()).isEqualTo(Release.Kind.WITHDRAWN);
    assertThat(released.substitution().confirmation()).isNull();
    assertThat(SubstitutionEvent.released(confirmed, released).type())
        .isEqualTo(SubstitutionEventType.SUBSTITUTE_WITHDRAWN);
    assertCode(
        () -> confirmed.withdraw(MARIA, "x", AT_THE_START, CAMPUS),
        ProblemCode.WITHDRAWAL_DEADLINE_PASSED);
    assertCode(
        () -> confirmed.withdraw(ADMIN, "x", BEFORE_THE_LESSON, CAMPUS),
        ProblemCode.NOT_DESIGNATED_SUBSTITUTE);
    assertCode(
        () -> waiting.withdraw(MARIA, "x", BEFORE_THE_LESSON, CAMPUS),
        ProblemCode.INVALID_STATUS_TRANSITION);
    assertThat(confirmed.canWithdraw(MARIA.id(), BEFORE_THE_LESSON, CAMPUS)).isTrue();
    assertThat(confirmed.canWithdraw(MARIA.id(), AT_THE_START, CAMPUS)).isFalse();
  }

  @Test
  void aRelevantEditOfAConfirmedOneClearsTheConfirmation() {
    Edited edited =
        confirmed.edit(
            JOAO, false, new Changes(null, WEDNESDAY.plusDays(7), null, null), true, NOW);

    assertThat(edited.after().status()).isEqualTo(SubstitutionStatus.WAITING_CONFIRMATION);
    assertThat(edited.after().confirmation()).isNull();
  }
}
