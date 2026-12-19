package com.arturferreto.subdoc.shared.domain;

import java.util.regex.Pattern;

public final class Texts {

  private static final Pattern EDGES = Pattern.compile("(?U)^\\s+|\\s+$");
  private static final Pattern RUNS = Pattern.compile("(?U)\\s+");

  private Texts() {}

  public static String strip(String text) {
    return EDGES.matcher(text).replaceAll("");
  }

  public static String collapse(String text) {
    return RUNS.matcher(strip(text)).replaceAll(" ");
  }
}
