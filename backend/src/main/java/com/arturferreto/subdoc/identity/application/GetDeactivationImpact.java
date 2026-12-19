package com.arturferreto.subdoc.identity.application;

import com.arturferreto.subdoc.identity.application.port.DeactivationCascade;
import com.arturferreto.subdoc.identity.application.port.DeactivationCascade.Impact;
import com.arturferreto.subdoc.identity.application.port.IdentityStore;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;

public class GetDeactivationImpact {

  private final IdentityStore store;
  private final DeactivationCascade cascade;

  public GetDeactivationImpact(IdentityStore store, DeactivationCascade cascade) {
    this.store = store;
    this.cascade = cascade;
  }

  public Impact impactOf(UserId id) {
    if (store.findUser(id).isEmpty()) {
      throw new DomainException(ProblemCode.NOT_FOUND, "The user does not exist");
    }
    return cascade.impactOf(id);
  }
}
