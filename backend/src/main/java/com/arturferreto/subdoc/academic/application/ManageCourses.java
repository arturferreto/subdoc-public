package com.arturferreto.subdoc.academic.application;

import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.academic.application.port.SubstitutionReferences;
import com.arturferreto.subdoc.academic.domain.Course;
import com.arturferreto.subdoc.academic.domain.CourseId;
import com.arturferreto.subdoc.academic.domain.RecordKind;
import com.arturferreto.subdoc.academic.domain.SchoolClass;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.shared.domain.Patch;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

public class ManageCourses {

  public record NewCourse(String name, String acronym) {}

  public record CoursePatch(Patch<String> name, Patch<String> acronym, Patch<Boolean> active) {}

  private static final String WHAT = "course";

  private final AcademicStore store;
  private final SubstitutionReferences substitutions;
  private final Clock clock;

  public ManageCourses(AcademicStore store, SubstitutionReferences substitutions, Clock clock) {
    this.store = store;
    this.substitutions = substitutions;
    this.clock = clock;
  }

  public Course create(CurrentUser actor, NewCourse request) {
    Course course =
        Course.create(
            store.newCourseId(), request.name(), request.acronym(), actor.id(), clock.instant());
    return store.inTransaction(
        tx -> {
          Records.requireFree(tx, course.uniqueKey(), WHAT);
          tx.save(course);
          tx.createUniqueKey(course.uniqueKey(), course.id().value());
          return course;
        });
  }

  public Course update(CurrentUser actor, CourseId id, long expectedVersion, CoursePatch patch) {
    Instant now = clock.instant();
    Revalidation revalidation = new Revalidation();
    Course changed =
        store.inTransaction(
            tx -> {
              Course before =
                  Records.require(tx.course(id), c -> c.audit().version(), expectedVersion, WHAT);
              Course after =
                  before.edit(patch.name(), patch.acronym(), patch.active(), actor.id(), now);
              if (after.equals(before)) {
                return before;
              }
              Records.KeyChange keyChange =
                  Records.keyChange(tx, before.uniqueKey(), after.uniqueKey(), id.value(), WHAT);
              List<SchoolClass> renamed =
                  after.name().equals(before.name()) ? List.of() : tx.classesOf(id);
              tx.save(after);
              Records.apply(tx, keyChange, before.uniqueKey(), after.uniqueKey(), id.value());
              for (SchoolClass schoolClass : renamed) {
                tx.copyCourseName(schoolClass.id(), after.name());
              }
              if (after.active() != before.active()) {
                revalidation.request(
                    tx, Revalidation.using(RecordKind.COURSE, id.value()), actor.id(), now);
              }
              return after;
            });
    revalidation.run(substitutions);
    return changed;
  }
}
