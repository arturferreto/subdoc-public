package com.arturferreto.subdoc.achievement.domain;

import com.arturferreto.subdoc.achievement.domain.AchievementRules.Reached;
import com.arturferreto.subdoc.identity.domain.UserId;
import java.time.Instant;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public record UserAchievements(
    UserId userId, Map<AchievementCode, Unlocked> unlocked, boolean stale, boolean backfill) {

  public record Unlocked(
      Instant at, UnlockingLesson lesson, boolean fromHistory, boolean celebrated) {}

  public UserAchievements {
    Objects.requireNonNull(userId, "userId");
    Map<AchievementCode, Unlocked> copy = new EnumMap<>(AchievementCode.class);
    copy.putAll(unlocked);
    unlocked = Collections.unmodifiableMap(copy);
  }

  public static UserAchievements none(UserId userId) {
    return new UserAchievements(userId, Map.of(), false, false);
  }

  public AchievementLevel level() {
    AchievementLevel highest = null;
    for (AchievementLevel level : AchievementLevel.values()) {
      if (unlocked.containsKey(level.code())) {
        highest = level;
      }
    }
    return highest;
  }

  public List<AchievementCode> fresh(Map<AchievementCode, Reached> reached) {
    return reached.keySet().stream().filter(code -> !unlocked.containsKey(code)).sorted().toList();
  }

  public UserAchievements evaluated(Map<AchievementCode, Reached> reached) {
    Map<AchievementCode, Unlocked> next = new EnumMap<>(AchievementCode.class);
    next.putAll(unlocked);
    reached.forEach(
        (code, first) ->
            next.putIfAbsent(code, new Unlocked(first.at(), first.lesson(), backfill, false)));
    return new UserAchievements(userId, next, false, false);
  }

  public UserAchievements celebrated(Collection<AchievementCode> codes) {
    Map<AchievementCode, Unlocked> next = new EnumMap<>(AchievementCode.class);
    next.putAll(unlocked);
    codes.forEach(
        code ->
            next.computeIfPresent(
                code, (key, u) -> new Unlocked(u.at(), u.lesson(), u.fromHistory(), true)));
    return new UserAchievements(userId, next, stale, backfill);
  }
}
