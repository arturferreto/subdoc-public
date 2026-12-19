package com.arturferreto.subdoc.achievement.domain;

import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.CAMPUS;
import static com.arturferreto.subdoc.substitution.domain.SubstitutionFixtures.NOW;
import static org.assertj.core.api.Assertions.assertThat;

import com.arturferreto.subdoc.academic.domain.LocalTimeRange;
import com.arturferreto.subdoc.academic.domain.Shift;
import com.arturferreto.subdoc.achievement.domain.AchievementRules.Reached;
import com.arturferreto.subdoc.achievement.domain.AchievementRules.Tally;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.notification.domain.Notification;
import com.arturferreto.subdoc.notification.domain.NotificationType;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AchievementNoticeTest {

  private static final UserId MARIA = new UserId("maria");
  private static final Instant EARLIER = Instant.parse("2026-10-13T12:00:00Z");
  private static final Instant LATER = Instant.parse("2026-10-14T12:00:00Z");

  @Test
  void oneAchievementNamesItAndCarriesItsCodeAndItsSubstitution() {
    Notification notice =
        notice(
            List.of(AchievementCode.LIFESAVER), reached(AchievementCode.LIFESAVER, EARLIER, "s1"));

    assertThat(notice.type()).isEqualTo(NotificationType.ACHIEVEMENT_UNLOCKED);
    assertThat(notice.achievementCode()).isEqualTo("LIFESAVER");
    assertThat(notice.title()).isEqualTo("Nova conquista: Salva-vidas");
    assertThat(notice.message())
        .isEqualTo("Você assumiu uma substituição que estava Aguardando substituto.");
    assertThat(notice.substitutionId()).isEqualTo("s1");
    assertThat(notice.userId()).isEqualTo(MARIA);
  }

  @Test
  void onlyLevelsAreALevelUpWithTheHighestAndTheTotal() {
    Map<AchievementCode, Reached> reached = new EnumMap<>(AchievementCode.class);
    reached.putAll(reached(AchievementCode.LEVEL_BRONZE, EARLIER, "s1"));
    reached.putAll(reached(AchievementCode.LEVEL_SILVER, LATER, "s2"));

    Notification notice =
        notice(List.of(AchievementCode.LEVEL_BRONZE, AchievementCode.LEVEL_SILVER), reached, 12);

    assertThat(notice.type()).isEqualTo(NotificationType.LEVEL_UP);
    assertThat(notice.achievementCode()).isNull();
    assertThat(notice.title()).isEqualTo("Você chegou ao nível Prata");
    assertThat(notice.message()).isEqualTo("12 aulas assumidas. Toque para ver seu progresso.");
    assertThat(notice.substitutionId()).isEqualTo("s2");
  }

  @Test
  void severalAreCountedAndListedWithoutACodeAndPointToTheLatestCompletion() {
    Map<AchievementCode, Reached> reached = new EnumMap<>(AchievementCode.class);
    reached.putAll(reached(AchievementCode.LIFESAVER, LATER, "s2"));
    reached.putAll(reached(AchievementCode.LAST_MINUTE, EARLIER, "s1"));
    reached.putAll(reached(AchievementCode.QUICK_RESPONSE, EARLIER, "s1"));

    Notification notice =
        notice(
            List.of(
                AchievementCode.LIFESAVER,
                AchievementCode.LAST_MINUTE,
                AchievementCode.QUICK_RESPONSE),
            reached);

    assertThat(notice.type()).isEqualTo(NotificationType.ACHIEVEMENT_UNLOCKED);
    assertThat(notice.achievementCode()).isNull();
    assertThat(notice.title()).isEqualTo("3 novas conquistas");
    assertThat(notice.message())
        .isEqualTo("Salva-vidas, Em cima da hora e Resposta rápida. Toque para ver.");
    assertThat(notice.substitutionId()).isEqualTo("s2");
  }

  @Test
  void aLevelWithAnotherOneIsAnAchievementWithoutACode() {
    Map<AchievementCode, Reached> reached = new EnumMap<>(AchievementCode.class);
    reached.putAll(reached(AchievementCode.FIRST_SUBSTITUTION, EARLIER, "s1"));
    reached.putAll(reached(AchievementCode.LEVEL_BRONZE, EARLIER, "s1"));

    Notification notice =
        notice(List.of(AchievementCode.FIRST_SUBSTITUTION, AchievementCode.LEVEL_BRONZE), reached);

    assertThat(notice.type()).isEqualTo(NotificationType.ACHIEVEMENT_UNLOCKED);
    assertThat(notice.achievementCode()).isNull();
    assertThat(notice.message()).isEqualTo("Primeira substituição e Nível Bronze. Toque para ver.");
  }

  @Test
  void theIdIsFixedByThePersonAndTheFirstOneSoARetryWritesItOnce() {
    Map<AchievementCode, Reached> reached = reached(AchievementCode.PLANNER, EARLIER, "s1");

    assertThat(notice(List.of(AchievementCode.PLANNER), reached).id())
        .isEqualTo(notice(List.of(AchievementCode.PLANNER), reached).id())
        .isEqualTo(Notification.achievementId(MARIA, "PLANNER"))
        .isNotEqualTo(Notification.achievementId(new UserId("joao"), "PLANNER"));
  }

  @Test
  void everyAchievementHasANameAndItsOwnMessage() {
    for (AchievementCode code : AchievementCode.values()) {
      Notification notice = notice(List.of(code), reached(code, EARLIER, "s1"));
      assertThat(notice.title()).as(code.name()).doesNotContain("{").isNotBlank();
      assertThat(notice.message()).as(code.name()).doesNotContain("{").isNotBlank();
    }
  }

  private static Notification notice(
      List<AchievementCode> fresh, Map<AchievementCode, Reached> reached) {
    return notice(fresh, reached, 7);
  }

  private static Notification notice(
      List<AchievementCode> fresh, Map<AchievementCode, Reached> reached, int periods) {
    return AchievementNotice.of(
        MARIA, fresh, new Tally(periods, 1, 1, Set.of(Shift.MORNING), reached), NOW, CAMPUS);
  }

  private static Map<AchievementCode, Reached> reached(
      AchievementCode code, Instant at, String substitution) {
    return Map.of(
        code,
        new Reached(
            at,
            new UnlockingLesson(
                new SubstitutionId(substitution),
                LocalDate.parse("2026-10-14"),
                new LocalTimeRange(LocalTime.parse("08:20"), LocalTime.parse("09:10")),
                "Química",
                "2º Ano")));
  }
}
