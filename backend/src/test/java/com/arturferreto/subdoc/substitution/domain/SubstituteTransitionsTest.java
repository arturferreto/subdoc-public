package com.arturferreto.subdoc.substitution.domain;

import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.ADMIN;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CHEMISTRY_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.JOAO;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M1;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MARIA;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.NOW;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.WEDNESDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.inStatus;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.pending;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.Patch;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.Instant;
import java.util.List;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class SubstituteTransitionsTest {

  private static final Instant LATER = NOW.plusSeconds(60);
  private static final Person ANA = new Person(new UserId("ana"), "Ana Lima");

  private final Substitution pending = pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, M1);

  private static Changes substitute(Person person) {
    return new Changes(null, null, null, null, Patch.of(person));
  }

  private static void assertCode(ThrowingCallable call, ProblemCode code) {
    assertThatThrownBy(call)
        .isInstanceOfSatisfying(DomainException.class, ex -> assertThat(ex.code()).isEqualTo(code));
  }

  private static void assertReaders(Substitution s) {
    assertThat(s.readerIds()).isEqualTo(s.participantIds());
  }

  @Test
  void row2CreatedWithASubstituteWaitsForTheConfirmation() {
    Substitution created =
        Substitution.create(
            new SubstitutionId("s1"),
            JOAO,
            JOAO,
            MARIA,
            CHEMISTRY_2,
            WEDNESDAY,
            List.of(M1),
            Justification.of("x"),
            SubstitutionType.ACTIVITY_APPLICATION,
            true,
            NOW);

    assertThat(created.status()).isEqualTo(SubstitutionStatus.WAITING_CONFIRMATION);
    assertThat(created.substitute()).isEqualTo(MARIA);
    assertThat(created.participantIds()).containsExactly(JOAO.id(), MARIA.id());
    assertReaders(created);
  }

  @Test
  void row3SettingTheSubstituteOfAPendingOne() {
    Edited edited = pending.edit(JOAO, false, substitute(MARIA), true, LATER);

    assertThat(edited.after().status()).isEqualTo(SubstitutionStatus.WAITING_CONFIRMATION);
    assertThat(edited.after().substitute()).isEqualTo(MARIA);
    assertThat(edited.substituteChanged()).isTrue();
    assertThat(edited.requiresReconfirmation()).isFalse();
    assertThat(SubstitutionEvent.edited(edited))
        .extracting(SubstitutionEvent::type)
        .containsExactly(SubstitutionEventType.SUBSTITUTE_CHANGED);
    assertThat(SubstitutionEvent.edited(edited).getFirst().metadata())
        .containsEntry("previous_substitute_id", null)
        .containsEntry("substitute_id", MARIA.id().value());
    assertReaders(edited.after());
  }

  @Test
  void row4ChangingTheSubstituteOfAConfirmedOneNeedsANewAcceptance() {
    Substitution confirmed = inStatus(pending, SubstitutionStatus.CONFIRMED, MARIA);

    Edited edited = confirmed.edit(ADMIN, true, substitute(ANA), true, LATER);

    assertThat(edited.after().status()).isEqualTo(SubstitutionStatus.WAITING_CONFIRMATION);
    assertThat(edited.after().substitute()).isEqualTo(ANA);
    assertThat(edited.requiresReconfirmation()).isTrue();
    assertThat(edited.after().readerIds()).containsExactly(JOAO.id(), ANA.id());
    assertThat(SubstitutionEvent.edited(edited))
        .extracting(SubstitutionEvent::type)
        .containsExactly(
            SubstitutionEventType.SUBSTITUTE_CHANGED,
            SubstitutionEventType.RECONFIRMATION_REQUIRED);
    assertThat(edited.after().lockEntries())
        .filteredOn(e -> e.role() == LockRole.SUBSTITUTE)
        .allMatch(e -> e.teacherId().equals(ANA.id()) && !e.confirmed());
  }

  @Test
  void row5RemovingTheSubstituteNeedsNoDeclaration() {
    for (SubstitutionStatus status :
        List.of(SubstitutionStatus.WAITING_CONFIRMATION, SubstitutionStatus.CONFIRMED)) {
      Substitution s = inStatus(pending, status, MARIA);

      Edited edited = s.edit(JOAO, false, substitute(null), false, LATER);

      assertThat(edited.after().status()).isEqualTo(SubstitutionStatus.PENDING_SUBSTITUTE);
      assertThat(edited.after().substitute()).isNull();
      assertThat(edited.requiresReconfirmation()).isFalse();
      assertReaders(edited.after());
    }
    Substitution completed = inStatus(pending, SubstitutionStatus.COMPLETED, MARIA);
    assertCode(
        () -> completed.edit(JOAO, false, substitute(null), false, LATER),
        ProblemCode.SUBSTITUTION_COMPLETED);
    assertThat(completed.edit(ADMIN, true, substitute(null), false, LATER).after().status())
        .isEqualTo(SubstitutionStatus.PENDING_SUBSTITUTE);
  }

  @Test
  void removingFromAPendingOneOrSettingTheSameSubstituteChangesNothing() {
    Substitution waiting = inStatus(pending, SubstitutionStatus.WAITING_CONFIRMATION, MARIA);

    assertThat(pending.edit(JOAO, false, substitute(null), true, LATER).changed()).isFalse();
    assertThat(waiting.edit(JOAO, false, substitute(MARIA), true, LATER).changed()).isFalse();
  }

  @Test
  void settingASubstituteReconfirmsTheDeclarationAndOnlyTheRequesterOrAnAdmin() {
    assertCode(
        () -> pending.edit(JOAO, false, substitute(MARIA), false, LATER),
        ProblemCode.VALIDATION_ERROR);
    assertCode(
        () -> pending.edit(MARIA, false, substitute(ANA), true, LATER), ProblemCode.FORBIDDEN);
  }

  @Test
  void row10AComposedEditChangesTheLessonAndTheSubstituteInOneStep() {
    Substitution confirmed = inStatus(pending, SubstitutionStatus.CONFIRMED, MARIA);

    Edited edited =
        confirmed.edit(
            JOAO,
            false,
            new Changes(null, null, List.of(M1, M2), null, Patch.of(ANA)),
            true,
            LATER);

    assertThat(edited.after().status()).isEqualTo(SubstitutionStatus.WAITING_CONFIRMATION);
    assertThat(SubstitutionEvent.edited(edited))
        .extracting(SubstitutionEvent::type)
        .containsExactly(
            SubstitutionEventType.UPDATED,
            SubstitutionEventType.SUBSTITUTE_CHANGED,
            SubstitutionEventType.RECONFIRMATION_REQUIRED);
  }

  @Test
  void row19AnAdminChangesTheSubstituteOfACompletedOne() {
    Substitution completed = inStatus(pending, SubstitutionStatus.COMPLETED, MARIA);

    Edited edited = completed.edit(ADMIN, true, substitute(ANA), true, LATER);

    assertThat(edited.after().status()).isEqualTo(SubstitutionStatus.WAITING_CONFIRMATION);
    assertThat(edited.requiresReconfirmation()).isTrue();
  }

  @Test
  void row21ReopeningKeepsTheSubstituteOrDropsTheOneWhoCanNoLongerTakeIt() {
    Substitution cancelled =
        inStatus(pending, SubstitutionStatus.WAITING_CONFIRMATION, MARIA)
            .cancel(JOAO, false, "x", LATER);

    Substitution kept = cancelled.reopen(JOAO, false, true, LATER);
    Substitution dropped = cancelled.reopen(JOAO, false, false, LATER);

    assertThat(kept.status()).isEqualTo(SubstitutionStatus.WAITING_CONFIRMATION);
    assertThat(kept.substitute()).isEqualTo(MARIA);
    assertThat(dropped.status()).isEqualTo(SubstitutionStatus.PENDING_SUBSTITUTE);
    assertThat(dropped.substitute()).isNull();
    assertReaders(kept);
    assertReaders(dropped);
  }
}
