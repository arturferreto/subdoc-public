package com.arturferreto.subdoc.achievement.domain;

import static com.arturferreto.subdoc.notification.domain.NotificationTexts.text;

import com.arturferreto.subdoc.achievement.domain.AchievementRules.Reached;
import com.arturferreto.subdoc.achievement.domain.AchievementRules.Tally;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.notification.domain.Notification;
import com.arturferreto.subdoc.notification.domain.NotificationType;
import java.time.Instant;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

public final class AchievementNotice {

  private AchievementNotice() {}

  public static Notification of(
      UserId to, List<AchievementCode> fresh, Tally tally, Instant now, ZoneId zone) {
    List<AchievementLevel> levels =
        Arrays.stream(AchievementLevel.values())
            .filter(level -> fresh.contains(level.code()))
            .toList();
    NotificationType type;
    String code = null;
    String title;
    String message;
    if (levels.size() == fresh.size()) {
      type = NotificationType.LEVEL_UP;
      title = text("LEVEL_UP", text("level." + levels.getLast().name()));
      message = text("LEVEL_UP.message", String.valueOf(tally.totalPeriods()));
    } else if (fresh.size() == 1) {
      type = NotificationType.ACHIEVEMENT_UNLOCKED;
      code = fresh.getFirst().name();
      title = text("ACHIEVEMENT_UNLOCKED", name(fresh.getFirst()));
      message = text("achievement." + code + ".done");
    } else {
      type = NotificationType.ACHIEVEMENT_UNLOCKED;
      title = text("ACHIEVEMENT_UNLOCKED.many", String.valueOf(fresh.size()));
      message = text("ACHIEVEMENT_UNLOCKED.many.message", names(fresh));
    }
    String substitutionId =
        fresh.stream()
            .map(tally.reached()::get)
            .max(Comparator.comparing(Reached::at))
            .orElseThrow()
            .lesson()
            .substitutionId()
            .value();
    return Notification.of(to, substitutionId, type, title, message, now, zone)
        .withId(Notification.achievementId(to, fresh.getFirst().name()))
        .withAchievementCode(code);
  }

  private static String name(AchievementCode code) {
    return text("achievement." + code.name());
  }

  private static String names(List<AchievementCode> codes) {
    List<String> names = codes.stream().map(AchievementNotice::name).toList();
    return text("list.and", String.join(", ", names.subList(0, names.size() - 1)), names.getLast());
  }
}
