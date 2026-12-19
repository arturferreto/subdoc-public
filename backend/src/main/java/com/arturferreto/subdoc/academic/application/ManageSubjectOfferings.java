package com.arturferreto.subdoc.academic.application;

import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.academic.application.port.SubstitutionReferences;
import com.arturferreto.subdoc.academic.domain.ClassId;
import com.arturferreto.subdoc.academic.domain.RecordKind;
import com.arturferreto.subdoc.academic.domain.SchoolClass;
import com.arturferreto.subdoc.academic.domain.Subject;
import com.arturferreto.subdoc.academic.domain.SubjectId;
import com.arturferreto.subdoc.academic.domain.SubjectOffering;
import com.arturferreto.subdoc.academic.domain.SubjectOfferingId;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.maintenance.domain.Selector;
import com.arturferreto.subdoc.shared.domain.Patch;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public class ManageSubjectOfferings {

  public record NewSubjectOffering(String classId, String subjectId) {}

  private static final String WHAT = "subject offering";

  private final AcademicStore store;
  private final SubstitutionReferences substitutions;
  private final Clock clock;

  public ManageSubjectOfferings(
      AcademicStore store, SubstitutionReferences substitutions, Clock clock) {
    this.store = store;
    this.substitutions = substitutions;
    this.clock = clock;
  }

  public SubjectOffering create(CurrentUser actor, NewSubjectOffering request) {
    ClassId classId = Records.reference(request.classId(), "class_id", ClassId::parse);
    SubjectId subjectId = Records.reference(request.subjectId(), "subject_id", SubjectId::parse);
    SubjectOfferingId id =
        SubjectOfferingId.parse(classId.value() + "__" + subjectId.value())
            .orElseThrow(() -> Records.missingReference("subject_id"));
    Instant now = clock.instant();
    Revalidation revalidation = new Revalidation();
    SubjectOffering created =
        store.inTransaction(
            tx -> {
              SchoolClass schoolClass =
                  tx.schoolClass(classId).orElseThrow(() -> Records.missingReference("class_id"));
              Subject subject =
                  tx.subject(subjectId).orElseThrow(() -> Records.missingReference("subject_id"));
              Optional<SubjectOffering> existing = tx.offering(id);
              if (existing.isPresent()) {
                SubjectOffering reactivated =
                    existing.get().reactivate(schoolClass, subject, actor.id(), now);
                tx.save(reactivated);
                revalidation.request(tx, usingIt(id), actor.id(), now);
                return reactivated;
              }
              SubjectOffering offering =
                  SubjectOffering.create(schoolClass, subject, actor.id(), now);
              tx.insert(offering);
              return offering;
            });
    revalidation.run(substitutions);
    return created;
  }

  private static List<Selector> usingIt(SubjectOfferingId id) {
    return Revalidation.using(RecordKind.SUBJECT_OFFERING, id.value());
  }

  public SubjectOffering update(
      CurrentUser actor, SubjectOfferingId id, long expectedVersion, Patch<Boolean> active) {
    Instant now = clock.instant();
    Revalidation revalidation = new Revalidation();
    SubjectOffering changed =
        store.inTransaction(
            tx -> {
              SubjectOffering before =
                  Records.require(tx.offering(id), o -> o.audit().version(), expectedVersion, WHAT);
              SubjectOffering after = before.edit(active, actor.id(), now);
              if (after.active() && !before.active()) {
                SubjectOffering.requireActiveReferences(
                    tx.schoolClass(before.classId()).orElseThrow(),
                    tx.subject(before.subjectId()).orElseThrow());
              }
              if (!after.equals(before)) {
                tx.save(after);
                revalidation.request(tx, usingIt(id), actor.id(), now);
              }
              return after;
            });
    revalidation.run(substitutions);
    return changed;
  }
}
