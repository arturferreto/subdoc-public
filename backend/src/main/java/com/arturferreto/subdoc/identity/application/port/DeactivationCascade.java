package com.arturferreto.subdoc.identity.application.port;

import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.maintenance.domain.MaintenanceTask;

public interface DeactivationCascade {

  record Impact(
      long requesterOpenCount,
      long requesterPastKeptCount,
      long substituteOpenCount,
      long substitutePastKeptCount,
      long dependentsFlaggedCount) {

    public static final Impact NONE = new Impact(0, 0, 0, 0, 0);
  }

  Impact impactOf(UserId userId);

  void process(MaintenanceTask task);
}
