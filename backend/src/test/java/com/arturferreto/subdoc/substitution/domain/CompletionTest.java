package com.arturferreto.subdoc.substitution.domain;

import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CAMPUS;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CHEMISTRY_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.FRIDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.JOAO;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M1;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MARIA;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MARIA_ON_FRIDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.NOW;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.WEDNESDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.inStatus;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.pending;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.slot;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.swap;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class CompletionTest {

  private static final TimeSlotSnapshot NIGHT = slot("n4", "4º Noite", "21:45", "22:35", 4);

  private static Substitution confirmed(Substitution s) {
    return inStatus(s, SubstitutionStatus.CONFIRMED, MARIA);
  }

  @Test
  void itCompletesOnlyOnceTheLastTimeSlotHasEndedInTheCampusZone() {
    Substitution night = confirmed(pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, NIGHT));
    Instant end = Instant.parse("2026-10-15T01:35:00Z");

    assertThat(night.completesAt(CAMPUS)).isEqualTo(end);
    assertThatThrownBy(() -> night.complete(end.minusSeconds(1), CAMPUS))
        .isInstanceOf(IllegalStateException.class);
    Substitution completed = night.complete(end, CAMPUS);

    assertThat(completed.status()).isEqualTo(SubstitutionStatus.COMPLETED);
    assertThat(completed.version()).isEqualTo(night.version() + 1);
    assertThat(completed.updatedAt()).isEqualTo(end);
    assertThat(completed.confirmation()).isEqualTo(night.confirmation());
    assertThat(completed.lockEntries()).isEqualTo(night.lockEntries());
  }

  @Test
  void aSwapCompletesOnlyAfterItsSwapLessonToo() {
    Substitution swap = confirmed(swap("s1", CHEMISTRY_2, WEDNESDAY, MARIA_ON_FRIDAY, M1));

    assertThat(swap.completesAt(CAMPUS))
        .isEqualTo(FRIDAY.atTime(MARIA_ON_FRIDAY.range().end()).atZone(CAMPUS).toInstant());
    assertThatThrownBy(() -> swap.complete(Instant.parse("2026-10-15T12:00:00Z"), CAMPUS))
        .isInstanceOf(IllegalStateException.class);
  }

  @Test
  void m71TheBadgeLeavesWithTheCompletionStickyOrNot() {
    Substitution flagged =
        confirmed(pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, M1))
            .flagged(ReviewReasonCode.PARTICIPANT_DEACTIVATED, ScheduleSide.MAIN, NOW);

    assertThat(flagged.complete(Instant.parse("2026-10-14T13:00:00Z"), CAMPUS).review()).isNull();
  }

  @Test
  void onlyAConfirmedOneIsCompleted() {
    Substitution waiting =
        inStatus(
            pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, M1),
            SubstitutionStatus.WAITING_CONFIRMATION,
            MARIA);

    assertThatThrownBy(() -> waiting.complete(Instant.parse("2026-10-20T12:00:00Z"), CAMPUS))
        .isInstanceOfSatisfying(
            DomainException.class,
            e -> assertThat(e.code()).isEqualTo(ProblemCode.INVALID_STATUS_TRANSITION));
  }
}
