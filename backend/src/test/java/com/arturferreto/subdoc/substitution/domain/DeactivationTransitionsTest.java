package com.arturferreto.subdoc.substitution.domain;

import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.ADMIN;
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

import java.time.Instant;
import org.junit.jupiter.api.Test;

class DeactivationTransitionsTest {

  private static final Instant LATER = NOW.plusSeconds(60);

  private final Substitution confirmed =
      inStatus(
          pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, M1), SubstitutionStatus.CONFIRMED, MARIA);

  @Test
  void row26TheDeactivatedRequestersSubstitutionIsCancelledWithoutAnAuthor() {
    Substitution flagged = confirmed.flagged(ReviewReasonCode.NON_SCHOOL_DAY, NOW);

    Substitution cancelled = flagged.requesterDeactivated(ADMIN.id(), LATER);

    assertThat(cancelled.status()).isEqualTo(SubstitutionStatus.CANCELLED);
    assertThat(cancelled.cancellation().by()).isNull();
    assertThat(cancelled.cancellation().reason()).isNull();
    assertThat(cancelled.cancellation().requesterDeactivated()).isTrue();
    assertThat(cancelled.cancellation().at()).isEqualTo(LATER);
    assertThat(cancelled.updatedById()).isEqualTo(ADMIN.id());
    assertThat(cancelled.version()).isEqualTo(confirmed.version() + 1);
    assertThat(cancelled.review()).isNull();
    SubstitutionEvent event = SubstitutionEvent.userDeactivated(flagged, cancelled);
    assertThat(event.type()).isEqualTo(SubstitutionEventType.CANCELLED);
    assertThat(event.userId()).isEqualTo(ADMIN.id());
    assertThat(event.metadata()).containsEntry("cause", "USER_DEACTIVATED");
  }

  @Test
  void row27TheDeactivatedSubstituteLeavesAndItWaitsForAnotherOne() {
    Substitution left = confirmed.substituteDeactivated(ADMIN.id(), LATER);

    assertThat(left.status()).isEqualTo(SubstitutionStatus.PENDING_SUBSTITUTE);
    assertThat(left.substitute()).isNull();
    assertThat(left.confirmation()).isNull();
    assertThat(left.readerIds()).containsExactly(JOAO.id());
    assertThat(left.lockEntries()).noneMatch(entry -> entry.role() == LockRole.SUBSTITUTE);
    SubstitutionEvent event = SubstitutionEvent.userDeactivated(confirmed, left);
    assertThat(event.type()).isEqualTo(SubstitutionEventType.SUBSTITUTE_CHANGED);
    assertThat(event.metadata())
        .containsEntry("previous_substitute_id", MARIA.id().value())
        .containsEntry("cause", "USER_DEACTIVATED");
  }

  @Test
  void aBadgeAboutTheSubstituteLeavesWithThemAndAnyOtherStays() {
    Substitution aboutMaria =
        confirmed.flagged(ReviewReasonCode.SUBSTITUTE_REGULAR_CLASS_CONFLICT, NOW);
    Substitution holiday = confirmed.flagged(ReviewReasonCode.NON_SCHOOL_DAY, NOW);

    assertThat(aboutMaria.substituteDeactivated(ADMIN.id(), LATER).review()).isNull();
    assertThat(holiday.substituteDeactivated(ADMIN.id(), LATER).review())
        .isEqualTo(holiday.review());
    Instant beforeTheLesson = Instant.parse("2026-10-14T11:00:00Z");
    assertThat(
            aboutMaria
                .withdraw(MARIA, "Fiquei doente", beforeTheLesson, SubstitutionFixtures.CAMPUS)
                .substitution()
                .review())
        .isNull();
  }

  @Test
  void aCancellationWithoutReasonIsOnlyTheAutomaticOne() {
    assertThatThrownBy(() -> new Cancellation(LATER, ADMIN, null))
        .isInstanceOf(NullPointerException.class);
  }

  @Test
  void onlyAnOpenOneCascades() {
    Substitution completed =
        inStatus(
            pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, M1), SubstitutionStatus.COMPLETED, MARIA);
    Substitution withoutSubstitute = pending("s2", JOAO, CHEMISTRY_2, WEDNESDAY, M1);

    assertThatThrownBy(() -> completed.requesterDeactivated(ADMIN.id(), LATER))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> completed.substituteDeactivated(ADMIN.id(), LATER))
        .isInstanceOf(IllegalStateException.class);
    assertThatThrownBy(() -> withoutSubstitute.substituteDeactivated(ADMIN.id(), LATER))
        .isInstanceOf(IllegalStateException.class);
  }
}
