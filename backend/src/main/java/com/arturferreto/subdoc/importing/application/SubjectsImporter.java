package com.arturferreto.subdoc.importing.application;

import com.arturferreto.subdoc.academic.application.ManageSubjects;
import com.arturferreto.subdoc.academic.application.ManageSubjects.NewSubject;
import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.academic.domain.Subject;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.importing.domain.ImportType;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class SubjectsImporter implements Importer {

  private final AcademicStore store;
  private final ManageSubjects subjects;
  private final Clock clock;

  public SubjectsImporter(AcademicStore store, ManageSubjects subjects, Clock clock) {
    this.store = store;
    this.subjects = subjects;
    this.clock = clock;
  }

  @Override
  public ImportType type() {
    return ImportType.SUBJECTS;
  }

  @Override
  public List<String> columns() {
    return List.of("name");
  }

  @Override
  public List<String> example() {
    return List.of("Matemática");
  }

  @Override
  public List<RowPlan> plan(CurrentUser actor, List<Map<String, String>> lines) {
    Instant now = clock.instant();
    Set<String> registered = new HashSet<>();
    store.findSubjects().forEach(subject -> registered.add(subject.uniqueKey().value()));
    Set<String> seen = new HashSet<>();
    List<RowPlan> plans = new ArrayList<>();
    for (Map<String, String> line : lines) {
      String name = line.get("name");
      plans.add(
          RowPlan.check(
              "name",
              () -> {
                String key =
                    Subject.create(store.newSubjectId(), name, actor.id(), now).uniqueKey().value();
                if (!seen.add(key)) {
                  return RowPlan.duplicate("name");
                }
                return registered.contains(key)
                    ? RowPlan.skip(key)
                    : RowPlan.create(key, () -> subjects.create(actor, new NewSubject(name)));
              }));
    }
    return plans;
  }
}
