package com.arturferreto.subdoc.importing.application;

import com.arturferreto.subdoc.academic.application.ManageSubjectOfferings;
import com.arturferreto.subdoc.academic.application.ManageSubjectOfferings.NewSubjectOffering;
import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.academic.domain.SchoolClass;
import com.arturferreto.subdoc.academic.domain.Subject;
import com.arturferreto.subdoc.academic.domain.SubjectOffering;
import com.arturferreto.subdoc.academic.domain.SubjectOfferingId;
import com.arturferreto.subdoc.identity.application.port.IdentityStore;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.importing.domain.ImportType;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class OfferingsImporter implements Importer {

  private final AcademicStore store;
  private final IdentityStore identity;
  private final ManageSubjectOfferings offerings;
  private final Clock clock;

  public OfferingsImporter(
      AcademicStore store, IdentityStore identity, ManageSubjectOfferings offerings, Clock clock) {
    this.store = store;
    this.identity = identity;
    this.offerings = offerings;
    this.clock = clock;
  }

  @Override
  public ImportType type() {
    return ImportType.SUBJECT_OFFERINGS;
  }

  @Override
  public List<String> columns() {
    return List.of("course_acronym", "class_name", "class_year", "subject_name");
  }

  @Override
  public List<String> example() {
    return List.of("TI", "1º Ano", "2027", "Matemática");
  }

  @Override
  public List<RowPlan> plan(CurrentUser actor, List<Map<String, String>> lines) {
    Instant now = clock.instant();
    References references = new References(store, identity);
    Set<String> seen = new HashSet<>();
    List<RowPlan> plans = new ArrayList<>();
    for (Map<String, String> line : lines) {
      plans.add(
          RowPlan.check(
              "subject_name",
              () -> {
                SchoolClass schoolClass = references.schoolClass(line);
                Subject subject = references.subject(line);
                SubjectOfferingId id = SubjectOfferingId.of(schoolClass.id(), subject.id());
                if (!seen.add(id.value())) {
                  return RowPlan.duplicate("subject_name");
                }
                if (references.offers(id)) {
                  return RowPlan.skip(id.value());
                }
                References.requireActive("class_name", schoolClass.active());
                References.requireActive("subject_name", subject.active());
                SubjectOffering.create(schoolClass, subject, actor.id(), now);
                NewSubjectOffering request =
                    new NewSubjectOffering(schoolClass.id().value(), subject.id().value());
                return RowPlan.create(id.value(), () -> offerings.create(actor, request));
              }));
    }
    return plans;
  }
}
