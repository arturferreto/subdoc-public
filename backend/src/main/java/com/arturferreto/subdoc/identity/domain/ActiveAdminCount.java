package com.arturferreto.subdoc.identity.domain;

import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;

public final class ActiveAdminCount {

  private ActiveAdminCount() {}

  public static int delta(User before, User after) {
    int was = before != null && before.isActiveAdmin() ? 1 : 0;
    int is = after.isActiveAdmin() ? 1 : 0;
    return is - was;
  }

  public static long next(long current, User before, User after) {
    int delta = delta(before, after);
    if (delta < 0 && current <= 1) {
      throw new DomainException(
          ProblemCode.LAST_ADMIN, "There must be at least one active administrator");
    }
    return current + delta;
  }
}
