package com.arturferreto.subdoc.platform.web;

import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;

public final class IfMatch {

  private IfMatch() {}

  public static long expectedVersion(String ifMatch) {
    if (ifMatch == null || ifMatch.isBlank()) {
      throw new DomainException(ProblemCode.PRECONDITION_REQUIRED, "If-Match is required");
    }
    String tag = ifMatch.strip();
    if (tag.startsWith("W/")) {
      tag = tag.substring(2);
    }
    if (tag.length() >= 2 && tag.startsWith("\"") && tag.endsWith("\"")) {
      tag = tag.substring(1, tag.length() - 1);
    }
    try {
      return Long.parseLong(tag);
    } catch (NumberFormatException e) {
      throw new DomainException(ProblemCode.VERSION_MISMATCH, "If-Match holds no version");
    }
  }
}
