package com.arturferreto.subdoc.substitution.domain;

import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.ADMIN;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CHEMISTRY_2;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.FRIDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.JOAO;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M1;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.M3;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MARIA;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.MARIA_ON_FRIDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.NOW;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.WEDNESDAY;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.inStatus;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.pending;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.swap;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class NeededTaskTest {

  private final Substitution created = pending("s1", JOAO, CHEMISTRY_2, WEDNESDAY, M1);
  private final Substitution waiting =
      inStatus(created, SubstitutionStatus.WAITING_CONFIRMATION, MARIA);

  @Test
  void aCreationWithoutSubstituteAndADeclineEachMakeATask() {
    assertThat(NeededTask.of(Map.of(), List.of(created), List.of(), NOW))
        .singleElement()
        .satisfies(
            task -> {
              assertThat(task.id()).isEqualTo("s1_1");
              assertThat(task.substitutionIds()).containsExactly(created.id());
              assertThat(task.leaveId()).isNull();
              assertThat(task.excluded()).containsExactly(JOAO.id());
            });

    Substitution declined = waiting.decline(ADMIN, true, "Avisou", NOW).substitution();
    assertThat(NeededTask.of(Map.of(waiting.id(), waiting), List.of(declined), List.of(), NOW))
        .singleElement()
        .satisfies(
            task -> {
              assertThat(task.id()).isEqualTo("s1_" + declined.version());
              assertThat(task.excluded()).containsExactlyInAnyOrder(ADMIN.id(), MARIA.id());
            });
  }

  @Test
  void nothingWhenItWasAlreadyPendingOrHasASubstituteOrIsASwap() {
    assertThat(NeededTask.of(Map.of(created.id(), created), List.of(created), List.of(), NOW))
        .isEmpty();
    assertThat(NeededTask.of(Map.of(), List.of(waiting), List.of(), NOW)).isEmpty();
    Substitution brokenSwap =
        swap("s2", CHEMISTRY_2, WEDNESDAY, MARIA_ON_FRIDAY, M1)
            .decline(MARIA, false, "x", NOW)
            .substitution();
    assertThat(NeededTask.of(Map.of(), List.of(brokenSwap), List.of(), NOW)).isEmpty();
  }

  @Test
  void theLessonsOfOneAbsenceGoInOneTask() {
    LeaveRef leave = new LeaveRef("leave1", WEDNESDAY, FRIDAY);
    Substitution first = created.inLeave(leave);
    Substitution second = pending("s3", JOAO, CHEMISTRY_2, FRIDAY, M1).inLeave(leave);

    assertThat(NeededTask.of(Map.of(), List.of(first), List.of(), NOW)).isEmpty();
    assertThat(NeededTask.of(Map.of(), List.of(), List.of(first, second, first), NOW))
        .singleElement()
        .satisfies(
            task -> {
              assertThat(task.substitutionIds()).containsExactly(first.id(), second.id());
              assertThat(task.leaveId()).isEqualTo("leave1");
              assertThat(task.versions()).containsExactly(1L, 1L);
              assertThat(task.sameWave(first)).isTrue();
              assertThat(
                      task.sameWave(inStatus(first, SubstitutionStatus.PENDING_SUBSTITUTE, null)))
                  .isFalse();
            });
  }

  @Test
  void anAbsenceOfOneDayNamesThatDayOnce() {
    LeaveRef leave = new LeaveRef("leave2", WEDNESDAY, WEDNESDAY);
    List<Substitution> lessons =
        List.of(
            created.inLeave(leave), pending("s5", JOAO, CHEMISTRY_2, WEDNESDAY, M3).inLeave(leave));

    assertThat(NotificationPolicy.needed(lessons, MARIA.id()).message())
        .isEqualTo("João Silva · Afastamento de 14/10");
  }
}
