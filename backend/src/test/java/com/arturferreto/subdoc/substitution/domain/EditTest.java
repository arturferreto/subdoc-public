package com.arturferreto.subdoc.substitution.domain;

import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.ADMIN;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CHEMISTRY_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.JOAO;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M1;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MARIA;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MATH_2;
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
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class EditTest {

  private static final Instant LATER = NOW.plusSeconds(60);
  private static final Person OTHER = new Person(new UserId("cid"), "Cid");
  private static final Changes NOTHING = new Changes(null, null, null, null);

  private final Substitution pending = pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, M1);

  private static void assertCode(ThrowingCallable call, ProblemCode code) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(DomainException.class, ex -> assertThat(ex.code()).isEqualTo(code));
  }

  private static Changes slots(TimeSlotSnapshot... slots) {
    return new Changes(null, null, List.of(slots), null);
  }

  @Test
  void row6APendingOrWaitingEditKeepsItsStatusAndReconfirmsTheDeclaration() {
    for (Substitution s :
        List.of(pending, inStatus(pending, SubstitutionStatus.WAITING_CONFIRMATION, MARIA))) {
      Edited edited =
          s.edit(
              ADMIN,
              true,
              new Changes(MATH_2, WEDNESDAY.plusDays(1), List.of(M2), null),
              true,
              LATER);

      assertThat(edited.after().status()).isEqualTo(s.status());
      assertThat(edited.changedFields())
          .containsExactly("subject_offering_id", "substitution_date", "time_slot_ids");
      assertThat(edited.requiresReconfirmation()).isFalse();
      assertThat(edited.after().lesson()).isEqualTo(MATH_2);
      assertThat(edited.after().timeSlots()).containsExactly(M2);
      assertThat(edited.after().activityDeclaredById()).isEqualTo(ADMIN.id());
      assertThat(edited.after().activityDeclaredAt()).isEqualTo(LATER);
      assertThat(edited.after().version()).isEqualTo(s.version() + 1);
      assertThat(edited.after().readerIds()).isEqualTo(edited.after().participantIds());
    }
  }

  @Test
  void row7ARelevantEditOfAConfirmedOneNeedsANewAcceptance() {
    Substitution confirmed = inStatus(pending, SubstitutionStatus.CONFIRMED, MARIA);

    Edited edited = confirmed.edit(JOAO, false, slots(M1, M2), true, LATER);

    assertThat(edited.after().status()).isEqualTo(SubstitutionStatus.WAITING_CONFIRMATION);
    assertThat(edited.requiresReconfirmation()).isTrue();
    assertThat(SubstitutionEvent.edited(edited))
        .extracting(SubstitutionEvent::type)
        .containsExactly(
            SubstitutionEventType.UPDATED, SubstitutionEventType.RECONFIRMATION_REQUIRED);
  }

  @Test
  void theSameValuesAreNotARelevantChange() {
    Substitution confirmed = inStatus(pending, SubstitutionStatus.CONFIRMED, MARIA);

    Edited edited =
        confirmed.edit(
            JOAO, false, new Changes(CHEMISTRY_2, WEDNESDAY, List.of(M1), null), true, LATER);

    assertThat(edited.relevant()).isFalse();
    assertThat(edited.after().status()).isEqualTo(SubstitutionStatus.CONFIRMED);
  }

  @Test
  void anEditWithoutChangesIsNotWritten() {
    Edited edited = pending.edit(ADMIN, true, NOTHING, true, LATER);

    assertThat(edited.changed()).isFalse();
    assertThat(edited.after()).isSameAs(pending);
    assertThat(edited.after().activityDeclaredById()).isEqualTo(JOAO.id());
    assertCode(
        () -> pending.edit(ADMIN, true, NOTHING, false, LATER), ProblemCode.VALIDATION_ERROR);
  }

  @Test
  void row12OnlyTheRequesterChangesTheJustificationWithoutReconfirmation() {
    Substitution confirmed = inStatus(pending, SubstitutionStatus.CONFIRMED, MARIA);
    Changes text = new Changes(null, null, null, Justification.of("Outra consulta"));

    Edited edited = confirmed.edit(JOAO, false, text, true, LATER);

    assertThat(edited.after().justification().value()).isEqualTo("Outra consulta");
    assertThat(edited.after().status()).isEqualTo(SubstitutionStatus.CONFIRMED);
    assertThat(SubstitutionEvent.edited(edited))
        .extracting(SubstitutionEvent::type)
        .containsExactly(
            SubstitutionEventType.UPDATED, SubstitutionEventType.JUSTIFICATION_UPDATED);
    assertCode(
        () -> confirmed.edit(ADMIN, true, text, true, LATER), ProblemCode.JUSTIFICATION_OWNER_ONLY);
    assertCode(() -> confirmed.edit(MARIA, false, text, true, LATER), ProblemCode.FORBIDDEN);
    assertThat(
            confirmed
                .edit(
                    ADMIN,
                    true,
                    new Changes(null, null, null, Justification.of("Consulta médica")),
                    true,
                    LATER)
                .justificationChanged())
        .isFalse();
  }

  @Test
  void row13NobodyChangesTheJustificationOfACompletedOrCancelledOne() {
    Substitution completed = inStatus(pending, SubstitutionStatus.COMPLETED, MARIA);
    Changes text = new Changes(null, null, null, Justification.of("Outra"));

    assertCode(
        () -> completed.edit(JOAO, false, text, true, LATER), ProblemCode.SUBSTITUTION_COMPLETED);
    assertCode(
        () -> completed.edit(ADMIN, true, text, true, LATER), ProblemCode.JUSTIFICATION_OWNER_ONLY);
    Substitution cancelled = pending.cancel(JOAO, false, "x", LATER);
    assertCode(
        () -> cancelled.edit(JOAO, false, text, true, LATER),
        ProblemCode.INVALID_STATUS_TRANSITION);
    assertThat(completed.canEditJustification(JOAO.id())).isFalse();
    assertThat(cancelled.canEditJustification(JOAO.id())).isFalse();
    assertThat(pending.canEditJustification(JOAO.id())).isTrue();
    assertThat(pending.canEditJustification(ADMIN.id())).isFalse();
  }

  @Test
  void row19AnAdminEditsACompletedOneBackToWaitingConfirmation() {
    Substitution completed = inStatus(pending, SubstitutionStatus.COMPLETED, MARIA);

    Edited edited = completed.edit(ADMIN, true, slots(M2), true, LATER);

    assertThat(edited.after().status()).isEqualTo(SubstitutionStatus.WAITING_CONFIRMATION);
    assertThat(edited.requiresReconfirmation()).isTrue();
    assertCode(
        () -> completed.edit(JOAO, false, slots(M2), true, LATER),
        ProblemCode.SUBSTITUTION_COMPLETED);
    assertThat(completed.canEdit(ADMIN.id(), true)).isTrue();
    assertThat(completed.canEdit(JOAO.id(), false)).isFalse();
  }

  @Test
  void row22ACancelledOneIsNotEditedAndTheDeclarationIsRequired() {
    Substitution cancelled = pending.cancel(JOAO, false, "x", LATER);

    assertCode(
        () -> cancelled.edit(ADMIN, true, NOTHING, true, LATER),
        ProblemCode.INVALID_STATUS_TRANSITION);
    assertCode(
        () -> pending.edit(JOAO, false, NOTHING, false, LATER), ProblemCode.VALIDATION_ERROR);
    assertCode(() -> pending.edit(OTHER, false, NOTHING, true, LATER), ProblemCode.FORBIDDEN);
    assertThat(pending.canEdit(OTHER.id(), false)).isFalse();
  }
}
