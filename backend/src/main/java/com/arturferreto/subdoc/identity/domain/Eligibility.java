package com.arturferreto.subdoc.identity.domain;

public final class Eligibility {

  private Eligibility() {}

  public static boolean hasSchedule(long activeScheduleCount) {
    return activeScheduleCount > 0;
  }

  public static boolean canSubstitute(boolean active, Role role, long activeScheduleCount) {
    return active && (role == Role.TEACHER || hasSchedule(activeScheduleCount));
  }
}
