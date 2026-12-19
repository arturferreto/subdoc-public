package com.arturferreto.subdoc.identity.application;

import com.arturferreto.subdoc.identity.application.port.DeactivationCascade;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.maintenance.domain.MaintenanceTask;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

public class RecordingDeactivationCascade implements DeactivationCascade {

  public final List<UserId> deactivated = new CopyOnWriteArrayList<>();
  public volatile boolean failing;

  @Override
  public Impact impactOf(UserId userId) {
    return Impact.NONE;
  }

  @Override
  public void process(MaintenanceTask task) {
    if (failing) {
      throw new IllegalStateException("test: Firestore unavailable");
    }
    deactivated.add(task.userId());
  }
}
