package com.arturferreto.subdoc.academic.application;

import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.academic.application.port.AcademicTransaction;
import com.arturferreto.subdoc.academic.domain.AcademicTerm;
import com.arturferreto.subdoc.academic.domain.AcademicTermId;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.shared.domain.Patch;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public class ManageAcademicTerms {

  public record NewAcademicTerm(Integer year, Integer semester, String startDate, String endDate) {}

  public record AcademicTermPatch(
      Patch<String> startDate, Patch<String> endDate, Patch<Boolean> active) {}

  private static final String WHAT = "academic term";

  private final AcademicStore store;
  private final Clock clock;

  public ManageAcademicTerms(AcademicStore store, Clock clock) {
    this.store = store;
    this.clock = clock;
  }

  public AcademicTerm create(CurrentUser actor, NewAcademicTerm request) {
    Instant now = clock.instant();
    AcademicTerm requested =
        AcademicTerm.create(
            request.year(),
            request.semester(),
            request.startDate(),
            request.endDate(),
            actor.id(),
            now);
    return store.inTransaction(
        tx -> {
          List<AcademicTerm> neighbours = tx.academicTerms(requested.neighbourIds());
          Optional<AcademicTerm> existing =
              neighbours.stream().filter(t -> t.id().equals(requested.id())).findFirst();
          AcademicTerm term =
              existing.isPresent()
                  ? existing.get().reactivate(requested, actor.id(), now)
                  : requested;
          term.requireCompatibleWith(neighbours);
          if (existing.isPresent()) {
            tx.save(term);
          } else {
            tx.insert(term);
          }
          return term;
        });
  }

  public AcademicTerm update(
      CurrentUser actor, AcademicTermId id, long expectedVersion, AcademicTermPatch patch) {
    Instant now = clock.instant();
    return store.inTransaction(
        tx -> {
          AcademicTerm before =
              Records.require(tx.academicTerm(id), t -> t.audit().version(), expectedVersion, WHAT);
          AcademicTerm after =
              before.edit(patch.startDate(), patch.endDate(), patch.active(), actor.id(), now);
          if (after.equals(before)) {
            return before;
          }
          after.requireCompatibleWith(neighbours(tx, after));
          tx.save(after);
          return after;
        });
  }

  private static List<AcademicTerm> neighbours(AcademicTransaction tx, AcademicTerm term) {
    return tx.academicTerms(term.neighbourIds());
  }
}
