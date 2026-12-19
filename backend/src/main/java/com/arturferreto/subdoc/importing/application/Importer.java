package com.arturferreto.subdoc.importing.application;

import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.importing.domain.ImportType;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import java.util.List;
import java.util.Map;

public interface Importer {

  ImportType type();

  List<String> columns();

  List<String> example();

  List<RowPlan> plan(CurrentUser actor, List<Map<String, String>> lines);

  default List<RowPlan> plan(CurrentUser actor, String jobId, List<Map<String, String>> lines) {
    return plan(actor, lines);
  }

  static Integer integer(Map<String, String> line, String column) {
    String value = line.get(column);
    try {
      return value == null ? null : Integer.valueOf(value);
    } catch (NumberFormatException e) {
      throw DomainException.invalid(column, FieldErrorCode.INVALID_FORMAT, "A whole number");
    }
  }
}
