package com.arturferreto.subdoc.substitution.application;

import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.substitution.application.SearchSubstitutions.SearchQuery;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore.ExportRow;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import com.arturferreto.subdoc.substitution.domain.SubstitutionSummary;
import java.util.ArrayList;
import java.util.List;

public class ExportSubstitutions {

  public record ExportQuery(
      String dateFrom,
      String dateTo,
      String teacherId,
      String courseId,
      String classId,
      String subjectId,
      List<String> statuses,
      String includeCancelled,
      String substitutionType) {}

  private static final int BATCH = 100;

  private final SubstitutionStore store;
  private final SearchSubstitutions search;

  public ExportSubstitutions(SubstitutionStore store, SearchSubstitutions search) {
    this.store = store;
    this.search = search;
  }

  public long count(ExportQuery query) {
    return selected(query).size();
  }

  public List<ExportRow> export(ExportQuery query) {
    List<SubstitutionSummary> oldestFirst = selected(query).reversed();
    List<ExportRow> rows = new ArrayList<>();
    for (int i = 0; i < oldestFirst.size(); i += BATCH) {
      rows.addAll(
          store.findForExport(
              oldestFirst.subList(i, Math.min(i + BATCH, oldestFirst.size())).stream()
                  .map(SubstitutionSummary::id)
                  .toList()));
    }
    return rows;
  }

  private List<SubstitutionSummary> selected(ExportQuery query) {
    List<FieldViolation> violations = new ArrayList<>();
    boolean includeCancelled = true;
    if ("false".equals(query.includeCancelled())) {
      includeCancelled = false;
    } else if (query.includeCancelled() != null && !"true".equals(query.includeCancelled())) {
      violations.add(
          new FieldViolation(
              "include_cancelled", FieldErrorCode.INVALID_VALUE, "include_cancelled is a boolean"));
    }
    List<SubstitutionSummary> items = List.of();
    try {
      items =
          search.all(
              new SearchQuery(
                  query.dateFrom(),
                  query.dateTo(),
                  query.teacherId(),
                  query.courseId(),
                  query.classId(),
                  query.subjectId(),
                  query.statuses(),
                  query.substitutionType(),
                  null,
                  null,
                  null,
                  null,
                  null,
                  null));
    } catch (DomainException e) {
      violations.addAll(e.violations());
    }
    if (!violations.isEmpty()) {
      throw DomainException.invalid(violations);
    }
    boolean withoutCancelled =
        !includeCancelled && (query.statuses() == null || query.statuses().isEmpty());
    return withoutCancelled
        ? items.stream().filter(item -> item.status() != SubstitutionStatus.CANCELLED).toList()
        : items;
  }
}
