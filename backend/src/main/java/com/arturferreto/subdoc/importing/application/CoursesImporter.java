package com.arturferreto.subdoc.importing.application;

import com.arturferreto.subdoc.academic.application.ManageCourses;
import com.arturferreto.subdoc.academic.application.ManageCourses.CoursePatch;
import com.arturferreto.subdoc.academic.application.ManageCourses.NewCourse;
import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.academic.domain.Course;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.importing.domain.ImportType;
import com.arturferreto.subdoc.shared.domain.Patch;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class CoursesImporter implements Importer {

  private final AcademicStore store;
  private final ManageCourses courses;
  private final Clock clock;

  public CoursesImporter(AcademicStore store, ManageCourses courses, Clock clock) {
    this.store = store;
    this.courses = courses;
    this.clock = clock;
  }

  @Override
  public ImportType type() {
    return ImportType.COURSES;
  }

  @Override
  public List<String> columns() {
    return List.of("name", "acronym");
  }

  @Override
  public List<String> example() {
    return List.of("Técnico em Informática", "TI");
  }

  @Override
  public List<RowPlan> plan(CurrentUser actor, List<Map<String, String>> lines) {
    Instant now = clock.instant();
    Map<String, Course> byKey = new HashMap<>();
    store.findCourses().forEach(course -> byKey.put(course.uniqueKey().value(), course));
    Set<String> seen = new HashSet<>();
    List<RowPlan> plans = new ArrayList<>();
    for (Map<String, String> line : lines) {
      String name = line.get("name");
      String acronym = line.get("acronym");
      plans.add(
          RowPlan.check(
              "acronym",
              () -> {
                Course course = Course.create(store.newCourseId(), name, acronym, actor.id(), now);
                String key = course.uniqueKey().value();
                if (!seen.add(key)) {
                  return RowPlan.duplicate("acronym");
                }
                Course existing = byKey.get(key);
                if (existing == null) {
                  return RowPlan.create(
                      key, () -> courses.create(actor, new NewCourse(name, acronym)));
                }
                Patch<String> newName = Patch.of(name);
                if (existing
                    .edit(newName, Patch.absent(), Patch.absent(), actor.id(), now)
                    .equals(existing)) {
                  return RowPlan.skip(key);
                }
                CoursePatch patch = new CoursePatch(newName, Patch.absent(), Patch.absent());
                return RowPlan.update(
                    key,
                    () -> courses.update(actor, existing.id(), existing.audit().version(), patch));
              }));
    }
    return plans;
  }
}
