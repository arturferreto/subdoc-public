package com.arturferreto.subdoc.academic.application;

import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.academic.application.port.SubstitutionReferences;
import com.arturferreto.subdoc.academic.domain.RecordKind;
import com.arturferreto.subdoc.academic.domain.TeachingScheduleId;
import com.arturferreto.subdoc.maintenance.domain.Selector;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.util.List;

public class GetRecordDeactivationImpact {

  private final AcademicStore store;
  private final SubstitutionReferences substitutions;

  public GetRecordDeactivationImpact(AcademicStore store, SubstitutionReferences substitutions) {
    this.store = store;
    this.substitutions = substitutions;
  }

  public long futureSubstitutionsCount(RecordKind kind, String id) {
    List<Selector> selectors =
        switch (kind) {
          case TEACHING_SCHEDULE ->
              TeachingScheduleId.parse(id)
                  .flatMap(store::findTeachingSchedule)
                  .map(Revalidation::using)
                  .orElseThrow(GetRecordDeactivationImpact::notFound);
          default -> {
            if (!store.exists(kind, id)) {
              throw notFound();
            }
            yield Revalidation.using(kind, id);
          }
        };
    return substitutions.openFutureSubstitutionsUsing(selectors);
  }

  private static DomainException notFound() {
    return new DomainException(ProblemCode.NOT_FOUND, "The record does not exist");
  }
}
