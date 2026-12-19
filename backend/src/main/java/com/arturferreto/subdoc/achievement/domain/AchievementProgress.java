package com.arturferreto.subdoc.achievement.domain;

public record AchievementProgress(int current, int target) {

  static AchievementProgress capped(int current, int target) {
    return new AchievementProgress(Math.min(current, target), target);
  }
}
