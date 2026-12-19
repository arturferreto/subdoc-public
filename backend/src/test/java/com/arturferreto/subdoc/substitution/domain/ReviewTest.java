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

class ReviewTest {

  private static final Instant LATER = NOW.plusSeconds(3600);

  private final Substitution waiting =
      inStatus(
          pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, M1),
          SubstitutionStatus.WAITING_CONFIRMATION,
          MARIA);
  private final Substitution confirmed =
      inStatus(
          pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, M1), SubstitutionStatus.CONFIRMED, MARIA);

  @Test
  void row24TheBadgeChangesNeitherTheStatusNorTheLocksNorTheVersion() {
    Substitution flagged = confirmed.flagged(ReviewReasonCode.NON_SCHOOL_DAY, LATER);

    assertThat(flagged.review()).isEqualTo(new Review(ReviewReasonCode.NON_SCHOOL_DAY, LATER));
    assertThat(flagged.status()).isEqualTo(SubstitutionStatus.CONFIRMED);
    assertThat(flagged.version()).isEqualTo(confirmed.version());
    assertThat(flagged.updatedAt()).isEqualTo(confirmed.updatedAt());
    assertThat(flagged.lockEntries()).isEqualTo(confirmed.lockEntries());
    SubstitutionEvent event = SubstitutionEvent.reviewRequired(flagged, ADMIN.id());
    assertThat(event.type()).isEqualTo(SubstitutionEventType.REVIEW_REQUIRED);
    assertThat(event.metadata()).containsEntry("review_reason_code", "NON_SCHOOL_DAY");
  }

  @Test
  void row24TheSameProblemAgainWritesNothingAndANewOneReplacesTheReason() {
    Substitution flagged = confirmed.flagged(ReviewReasonCode.NON_SCHOOL_DAY, NOW);

    assertThat(flagged.flagged(ReviewReasonCode.NON_SCHOOL_DAY, LATER)).isSameAs(flagged);
    assertThat(flagged.flagged(ReviewReasonCode.SUBSTITUTE_REGULAR_CLASS_CONFLICT, LATER).review())
        .isEqualTo(new Review(ReviewReasonCode.SUBSTITUTE_REGULAR_CLASS_CONFLICT, LATER));
  }

  @Test
  void row24OnlyAnOpenSubstitutionGetsTheBadge() {
    Substitution cancelled = confirmed.cancel(JOAO, false, "Não preciso mais", NOW);

    assertThatThrownBy(() -> cancelled.flagged(ReviewReasonCode.NON_SCHOOL_DAY, LATER))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void row25ARevalidationThatPassesAgainClearsIt() {
    Substitution resolved = confirmed.flagged(ReviewReasonCode.NON_SCHOOL_DAY, NOW).resolved();

    assertThat(resolved.review()).isNull();
    assertThat(resolved.version()).isEqualTo(confirmed.version());
    assertThat(SubstitutionEvent.reviewResolved(resolved, ADMIN.id(), LATER).type())
        .isEqualTo(SubstitutionEventType.REVIEW_RESOLVED);
  }

  @Test
  void aCancellationClearsItButAnEditOrAnAnswerLeavesItToTheChecks() {
    Substitution flagged =
        confirmed.flagged(ReviewReasonCode.LESSON_NOT_IN_REQUESTER_SCHEDULE, NOW);

    assertThat(flagged.cancel(JOAO, false, "Não preciso mais", LATER).review()).isNull();
    Edited edited =
        flagged.edit(
            JOAO, false, new Changes(null, WEDNESDAY.plusDays(7), null, null), true, LATER);
    assertThat(edited.after().review()).isEqualTo(flagged.review());
    assertThat(flagged.edit(JOAO, false, new Changes(null, null, null, null), true, LATER).after())
        .isSameAs(flagged);
    assertThat(
            waiting
                .flagged(ReviewReasonCode.NON_SCHOOL_DAY, NOW)
                .accept(MARIA, false, LATER)
                .review())
        .isNotNull();
  }
}
