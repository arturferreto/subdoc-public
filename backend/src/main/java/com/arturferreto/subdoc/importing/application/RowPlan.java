package com.arturferreto.subdoc.importing.application;

import com.arturferreto.subdoc.importing.domain.ImportRow.Action;
import com.arturferreto.subdoc.importing.domain.ImportRow.CellError;
import com.arturferreto.subdoc.importing.domain.ImportTexts;
import com.arturferreto.subdoc.shared.domain.DomainException;
import java.util.List;
import java.util.function.Supplier;

public record RowPlan(String naturalKey, Action action, List<CellError> errors, Runnable write) {

  public static RowPlan create(String key, Runnable write) {
    return new RowPlan(key, Action.CREATE, List.of(), write);
  }

  public static RowPlan update(String key, Runnable write) {
    return new RowPlan(key, Action.UPDATE, List.of(), write);
  }

  public static RowPlan skip(String key) {
    return new RowPlan(key, Action.SKIP, List.of(), () -> {});
  }

  public static RowPlan invalid(List<CellError> errors) {
    return new RowPlan(null, null, errors, () -> {});
  }

  public static RowPlan duplicate(String column) {
    return invalid(List.of(error(column, "DUPLICATE_IN_FILE")));
  }

  public static RowPlan check(String column, Supplier<RowPlan> check) {
    try {
      return check.get();
    } catch (DomainException e) {
      return invalid(errors(e, column));
    } catch (References.Refused e) {
      return invalid(List.of(e.error));
    }
  }

  public static List<CellError> errors(DomainException e, String column) {
    if (e.violations().isEmpty()) {
      return List.of(error(column, e.code().name()));
    }
    return e.violations().stream().map(v -> error(v.field(), v.code().name())).toList();
  }

  public static CellError error(String column, String code) {
    return new CellError(column, code, ImportTexts.error(code));
  }
}
