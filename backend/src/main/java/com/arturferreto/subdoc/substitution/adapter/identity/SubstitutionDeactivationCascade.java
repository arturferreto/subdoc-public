package com.arturferreto.subdoc.substitution.adapter.identity;

import com.arturferreto.subdoc.identity.application.port.DeactivationCascade;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.maintenance.domain.MaintenanceTask;
import com.arturferreto.subdoc.substitution.application.CascadeDeactivation;
import org.springframework.stereotype.Component;

@Component
class SubstitutionDeactivationCascade implements DeactivationCascade {

  private final CascadeDeactivation cascade;

  SubstitutionDeactivationCascade(CascadeDeactivation cascade) {
    this.cascade = cascade;
  }

  @Override
  public Impact impactOf(UserId userId) {
    CascadeDeactivation.Impact impact = cascade.impactOf(userId);
    return new Impact(
        impact.requesterOpen(),
        impact.requesterPastKept(),
        impact.substituteOpen(),
        impact.substitutePastKept(),
        impact.dependentsFlagged());
  }

  @Override
  public void process(MaintenanceTask task) {
    cascade.process(task);
  }
}
