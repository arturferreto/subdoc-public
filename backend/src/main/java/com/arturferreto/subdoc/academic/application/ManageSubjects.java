package com.arturferreto.subdoc.academic.application;

import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.academic.application.port.SubstitutionReferences;
import com.arturferreto.subdoc.academic.domain.RecordKind;
import com.arturferreto.subdoc.academic.domain.Subject;
import com.arturferreto.subdoc.academic.domain.SubjectId;
import com.arturferreto.subdoc.academic.domain.SubjectOffering;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.shared.domain.Patch;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

public class ManageSubjects {

  public record NewSubject(String name) {}

  public record SubjectPatch(Patch<String> name, Patch<Boolean> active) {}

  private static final String WHAT = "subject";

  private final AcademicStore store;
  private final SubstitutionReferences substitutions;
  private final Clock clock;

  public ManageSubjects(AcademicStore store, SubstitutionReferences substitutions, Clock clock) {
    this.store = store;
    this.substitutions = substitutions;
    this.clock = clock;
  }

  public Subject create(CurrentUser actor, NewSubject request) {
    Subject subject =
        Subject.create(store.newSubjectId(), request.name(), actor.id(), clock.instant());
    return store.inTransaction(
        tx -> {
          Records.requireFree(tx, subject.uniqueKey(), WHAT);
          tx.save(subject);
          tx.createUniqueKey(subject.uniqueKey(), subject.id().value());
          return subject;
        });
  }

  public Subject update(CurrentUser actor, SubjectId id, long expectedVersion, SubjectPatch patch) {
    Instant now = clock.instant();
    Revalidation revalidation = new Revalidation();
    Subject changed =
        store.inTransaction(
            tx -> {
              Subject before =
                  Records.require(tx.subject(id), s -> s.audit().version(), expectedVersion, WHAT);
              Subject after = before.edit(patch.name(), patch.active(), actor.id(), now);
              if (after.equals(before)) {
                return before;
              }
              Records.KeyChange keyChange =
                  Records.keyChange(tx, before.uniqueKey(), after.uniqueKey(), id.value(), WHAT);
              List<SubjectOffering> renamed =
                  after.name().equals(before.name()) ? List.of() : tx.offeringsOfSubject(id);
              tx.save(after);
              Records.apply(tx, keyChange, before.uniqueKey(), after.uniqueKey(), id.value());
              for (SubjectOffering offering : renamed) {
                tx.copySubjectName(offering.id(), after.name());
              }
              if (after.active() != before.active()) {
                revalidation.request(
                    tx, Revalidation.using(RecordKind.SUBJECT, id.value()), actor.id(), now);
              }
              return after;
            });
    revalidation.run(substitutions);
    return changed;
  }
}
