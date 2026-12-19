package com.arturferreto.subdoc.academic.application;

import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.academic.application.port.SubstitutionReferences;
import com.arturferreto.subdoc.academic.domain.ClassId;
import com.arturferreto.subdoc.academic.domain.Course;
import com.arturferreto.subdoc.academic.domain.CourseId;
import com.arturferreto.subdoc.academic.domain.RecordKind;
import com.arturferreto.subdoc.academic.domain.SchoolClass;
import com.arturferreto.subdoc.academic.domain.SubjectOffering;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.shared.domain.Patch;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

public class ManageClasses {

  public record NewClass(String courseId, String name, Integer year, Integer semester) {}

  public record ClassPatch(
      Patch<String> name, Patch<Integer> year, Patch<Integer> semester, Patch<Boolean> active) {}

  private static final String WHAT = "class";

  private final AcademicStore store;
  private final SubstitutionReferences substitutions;
  private final Clock clock;

  public ManageClasses(AcademicStore store, SubstitutionReferences substitutions, Clock clock) {
    this.store = store;
    this.substitutions = substitutions;
    this.clock = clock;
  }

  public SchoolClass create(CurrentUser actor, NewClass request) {
    CourseId courseId = Records.reference(request.courseId(), "course_id", CourseId::parse);
    ClassId id = store.newClassId();
    Instant now = clock.instant();
    return store.inTransaction(
        tx -> {
          Course course =
              tx.course(courseId).orElseThrow(() -> Records.missingReference("course_id"));
          SchoolClass schoolClass =
              SchoolClass.create(
                  id, course, request.name(), request.year(), request.semester(), actor.id(), now);
          Records.requireFree(tx, schoolClass.uniqueKey(), WHAT);
          tx.save(schoolClass);
          tx.createUniqueKey(schoolClass.uniqueKey(), id.value());
          return schoolClass;
        });
  }

  public SchoolClass update(CurrentUser actor, ClassId id, long expectedVersion, ClassPatch patch) {
    Instant now = clock.instant();
    Revalidation revalidation = new Revalidation();
    SchoolClass changed =
        store.inTransaction(
            tx -> {
              SchoolClass before =
                  Records.require(
                      tx.schoolClass(id), c -> c.audit().version(), expectedVersion, WHAT);
              SchoolClass after =
                  before.edit(
                      patch.name(),
                      patch.year(),
                      patch.semester(),
                      patch.active(),
                      actor.id(),
                      now);
              if (after.equals(before)) {
                return before;
              }
              if (after.active() && !before.active()) {
                tx.course(before.courseId()).ifPresent(SchoolClass::requireActiveCourse);
              }
              Records.KeyChange keyChange =
                  Records.keyChange(tx, before.uniqueKey(), after.uniqueKey(), id.value(), WHAT);
              List<SubjectOffering> renamed =
                  after.name().equals(before.name()) ? List.of() : tx.offeringsOfClass(id);
              tx.save(after);
              Records.apply(tx, keyChange, before.uniqueKey(), after.uniqueKey(), id.value());
              for (SubjectOffering offering : renamed) {
                tx.copyClassName(offering.id(), after.name());
              }
              if (after.active() != before.active()) {
                revalidation.request(
                    tx, Revalidation.using(RecordKind.SCHOOL_CLASS, id.value()), actor.id(), now);
              }
              return after;
            });
    revalidation.run(substitutions);
    return changed;
  }
}
