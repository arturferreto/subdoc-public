package com.arturferreto.subdoc.importing.application;

import com.arturferreto.subdoc.academic.application.ManageClasses;
import com.arturferreto.subdoc.academic.application.ManageClasses.ClassPatch;
import com.arturferreto.subdoc.academic.application.ManageClasses.NewClass;
import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.academic.domain.Course;
import com.arturferreto.subdoc.academic.domain.SchoolClass;
import com.arturferreto.subdoc.academic.domain.UniqueKey;
import com.arturferreto.subdoc.identity.application.port.IdentityStore;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.importing.domain.ImportType;
import com.arturferreto.subdoc.shared.domain.Patch;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ClassesImporter implements Importer {

  private final AcademicStore store;
  private final IdentityStore identity;
  private final ManageClasses classes;
  private final Clock clock;

  public ClassesImporter(
      AcademicStore store, IdentityStore identity, ManageClasses classes, Clock clock) {
    this.store = store;
    this.identity = identity;
    this.classes = classes;
    this.clock = clock;
  }

  @Override
  public ImportType type() {
    return ImportType.CLASSES;
  }

  @Override
  public List<String> columns() {
    return List.of("course_acronym", "name", "year", "semester");
  }

  @Override
  public List<String> example() {
    return List.of("TI", "1º Ano", "2027", "");
  }

  @Override
  public List<RowPlan> plan(CurrentUser actor, List<Map<String, String>> lines) {
    Instant now = clock.instant();
    References references = new References(store, identity);
    Set<String> seen = new HashSet<>();
    List<RowPlan> plans = new ArrayList<>();
    for (Map<String, String> line : lines) {
      String name = line.get("name");
      plans.add(
          RowPlan.check(
              "course_acronym",
              () -> {
                Course course = references.course(line);
                Integer year = Importer.integer(line, "year");
                Integer semester = Importer.integer(line, "semester");
                SchoolClass existing =
                    name == null || year == null
                        ? null
                        : references.schoolClass(UniqueKey.className(course.id(), name, year));
                if (existing == null) {
                  SchoolClass created =
                      SchoolClass.create(
                          store.newClassId(), course, name, year, semester, actor.id(), now);
                  String key = created.uniqueKey().value();
                  if (!seen.add(key)) {
                    return RowPlan.duplicate("name");
                  }
                  NewClass request = new NewClass(course.id().value(), name, year, semester);
                  return RowPlan.create(key, () -> classes.create(actor, request));
                }
                String key = existing.uniqueKey().value();
                if (!seen.add(key)) {
                  return RowPlan.duplicate("name");
                }
                Patch<Integer> newSemester = Patch.of(semester);
                if (existing
                    .edit(
                        Patch.absent(),
                        Patch.absent(),
                        newSemester,
                        Patch.absent(),
                        actor.id(),
                        now)
                    .equals(existing)) {
                  return RowPlan.skip(key);
                }
                ClassPatch patch =
                    new ClassPatch(Patch.absent(), Patch.absent(), newSemester, Patch.absent());
                return RowPlan.update(
                    key,
                    () -> classes.update(actor, existing.id(), existing.audit().version(), patch));
              }));
    }
    return plans;
  }
}
