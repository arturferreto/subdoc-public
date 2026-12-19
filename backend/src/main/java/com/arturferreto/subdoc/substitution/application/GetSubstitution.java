package com.arturferreto.subdoc.substitution.application;

import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore;
import com.arturferreto.subdoc.substitution.domain.Release;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;

public class GetSubstitution {

  public record SubstitutionView(
      Substitution substitution, boolean justificationVisible, Release lastRelease) {

    public SubstitutionView(Substitution substitution, boolean justificationVisible) {
      this(substitution, justificationVisible, null);
    }

    public String justification() {
      return justificationVisible ? substitution.justification().value() : null;
    }
  }

  private final SubstitutionStore store;

  public GetSubstitution(SubstitutionStore store) {
    this.store = store;
  }

  public SubstitutionView get(CurrentUser actor, String id) {
    Substitution substitution =
        SubstitutionId.parse(id)
            .flatMap(store::find)
            .orElseThrow(
                () ->
                    new DomainException(ProblemCode.NOT_FOUND, "The substitution does not exist"));
    return view(
        actor,
        substitution,
        substitution.substitute() == null
            ? store.findLastRelease(substitution).orElse(null)
            : null);
  }

  public static SubstitutionView view(CurrentUser actor, Substitution substitution) {
    return view(actor, substitution, null);
  }

  public static SubstitutionView view(
      CurrentUser actor, Substitution substitution, Release release) {
    return new SubstitutionView(
        substitution,
        substitution.canReadJustification(actor.id(), actor.isAdmin()),
        release != null && release.readableBy(actor.id(), actor.isAdmin()) ? release : null);
  }
}
