package com.arturferreto.subdoc.achievement.domain;

public enum AchievementLevel {
  BRONZE(5, AchievementCode.LEVEL_BRONZE),
  SILVER(10, AchievementCode.LEVEL_SILVER),
  GOLD(25, AchievementCode.LEVEL_GOLD),
  DIAMOND(50, AchievementCode.LEVEL_DIAMOND);

  private final int minPeriods;
  private final AchievementCode code;

  AchievementLevel(int minPeriods, AchievementCode code) {
    this.minPeriods = minPeriods;
    this.code = code;
  }

  public int minPeriods() {
    return minPeriods;
  }

  public AchievementCode code() {
    return code;
  }
}
