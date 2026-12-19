package com.arturferreto.subdoc.achievement.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.groups.Tuple.tuple;

import com.arturferreto.subdoc.academic.domain.LocalTimeRange;
import com.arturferreto.subdoc.achievement.domain.AchievementRules.Reached;
import com.arturferreto.subdoc.achievement.domain.UserAchievements.Unlocked;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class UserAchievementsTest {

  private static final UserId MARIA = new UserId("maria");
  private static final Instant FIRST = Instant.parse("2026-10-14T12:00:00Z");
  private static final Instant LATER = Instant.parse("2026-10-16T12:00:00Z");

  @Test
  void theLevelsNeedFiveTenTwentyFiveAndFiftyPeriods() {
    assertThat(AchievementLevel.values())
        .extracting(AchievementLevel::minPeriods, AchievementLevel::code)
        .containsExactly(
            tuple(5, AchievementCode.LEVEL_BRONZE),
            tuple(10, AchievementCode.LEVEL_SILVER),
            tuple(25, AchievementCode.LEVEL_GOLD),
            tuple(50, AchievementCode.LEVEL_DIAMOND));
  }

  @Test
  void anEvaluationUnlocksWhatIsNewAndKeepsWhatNoLongerHolds() {
    UserAchievements before =
        UserAchievements.none(MARIA)
            .evaluated(
                Map.of(
                    AchievementCode.FIRST_SUBSTITUTION, reached(FIRST, "s1"),
                    AchievementCode.LEVEL_BRONZE, reached(FIRST, "s1"),
                    AchievementCode.LEVEL_SILVER, reached(FIRST, "s1")));

    Map<AchievementCode, Reached> now =
        Map.of(
            AchievementCode.FIRST_SUBSTITUTION, reached(LATER, "s2"),
            AchievementCode.LIFESAVER, reached(LATER, "s2"));

    assertThat(before.fresh(now)).containsExactly(AchievementCode.LIFESAVER);
    UserAchievements after = before.evaluated(now);
    assertThat(after.unlocked().keySet())
        .containsExactly(
            AchievementCode.FIRST_SUBSTITUTION,
            AchievementCode.LEVEL_BRONZE,
            AchievementCode.LEVEL_SILVER,
            AchievementCode.LIFESAVER);
    assertThat(after.unlocked().get(AchievementCode.FIRST_SUBSTITUTION).at()).isEqualTo(FIRST);
    assertThat(after.level()).isEqualTo(AchievementLevel.SILVER);
  }

  @Test
  void theReleasesEvaluationUnlocksFromHistoryAndClearsBothFlags() {
    UserAchievements flagged = new UserAchievements(MARIA, Map.of(), true, true);

    UserAchievements evaluated =
        flagged.evaluated(Map.of(AchievementCode.FIRST_SUBSTITUTION, reached(FIRST, "s1")));

    assertThat(evaluated.unlocked().get(AchievementCode.FIRST_SUBSTITUTION))
        .isEqualTo(new Unlocked(FIRST, lesson("s1"), true, false));
    assertThat(evaluated.stale()).isFalse();
    assertThat(evaluated.backfill()).isFalse();
    UserAchievements next =
        new UserAchievements(MARIA, evaluated.unlocked(), true, false)
            .evaluated(Map.of(AchievementCode.LIFESAVER, reached(LATER, "s2")));
    assertThat(next.unlocked().get(AchievementCode.LIFESAVER).fromHistory()).isFalse();
  }

  @Test
  void celebratingMarksOnlyWhatIsUnlockedAndKeepsTheFlags() {
    UserAchievements stored =
        new UserAchievements(
            MARIA,
            Map.of(
                AchievementCode.FIRST_SUBSTITUTION,
                new Unlocked(FIRST, lesson("s1"), false, false)),
            true,
            false);

    UserAchievements celebrated =
        stored.celebrated(
            List.of(
                AchievementCode.FIRST_SUBSTITUTION,
                AchievementCode.FIRST_SUBSTITUTION,
                AchievementCode.PLANNER));

    assertThat(celebrated.unlocked()).containsOnlyKeys(AchievementCode.FIRST_SUBSTITUTION);
    assertThat(celebrated.unlocked().get(AchievementCode.FIRST_SUBSTITUTION).celebrated()).isTrue();
    assertThat(celebrated.stale()).isTrue();
    assertThat(celebrated.celebrated(List.of(AchievementCode.FIRST_SUBSTITUTION)))
        .isEqualTo(celebrated);
  }

  @Test
  void noLevelBeforeBronze() {
    assertThat(UserAchievements.none(MARIA).level()).isNull();
  }

  private static Reached reached(Instant at, String substitution) {
    return new Reached(at, lesson(substitution));
  }

  private static UnlockingLesson lesson(String substitution) {
    return new UnlockingLesson(
        new SubstitutionId(substitution),
        LocalDate.parse("2026-10-14"),
        new LocalTimeRange(LocalTime.parse("08:20"), LocalTime.parse("09:10")),
        "Química",
        "2º Ano");
  }
}
