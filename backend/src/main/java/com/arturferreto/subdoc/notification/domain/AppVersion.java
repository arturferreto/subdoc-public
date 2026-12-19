package com.arturferreto.subdoc.notification.domain;

public final class AppVersion {

  public static final String VOLUNTEER = "1.1.0";

  private AppVersion() {}

  public static boolean atLeast(String version, String minimum) {
    int[] v = parse(version);
    int[] min = parse(minimum);
    if (v == null) {
      return false;
    }
    for (int i = 0; i < 3; i++) {
      if (v[i] != min[i]) {
        return v[i] > min[i];
      }
    }
    return true;
  }

  private static int[] parse(String version) {
    if (version == null) {
      return null;
    }
    String[] parts = version.split("[-+]", 2)[0].split("\\.");
    if (parts.length != 3) {
      return null;
    }
    int[] numbers = new int[3];
    try {
      for (int i = 0; i < 3; i++) {
        numbers[i] = Integer.parseInt(parts[i]);
      }
    } catch (NumberFormatException e) {
      return null;
    }
    return numbers;
  }
}
