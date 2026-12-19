package com.arturferreto.subdoc.academic.domain;

import java.util.regex.Pattern;

final class RecordId {

  private static final Pattern VALID = Pattern.compile("[A-Za-z0-9_-]{1,64}");

  private RecordId() {}

  static boolean isValid(String value) {
    return value != null && VALID.matcher(value).matches();
  }

  static String require(String value, String what) {
    if (!isValid(value)) {
      throw new IllegalArgumentException("Invalid " + what + " id");
    }
    return value;
  }
}
