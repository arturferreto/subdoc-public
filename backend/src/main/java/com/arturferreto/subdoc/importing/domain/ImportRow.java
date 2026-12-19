package com.arturferreto.subdoc.importing.domain;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record ImportRow(
    int number,
    Map<String, String> data,
    String naturalKey,
    Action action,
    List<CellError> errors,
    boolean persisted) {

  public enum Action {
    CREATE,
    UPDATE,
    SKIP
  }

  public record CellError(String column, String code, String message) {}

  public ImportRow {
    data = Collections.unmodifiableMap(new LinkedHashMap<>(data));
    errors = List.copyOf(errors);
  }

  public boolean valid() {
    return errors.isEmpty();
  }

  public ImportRow written() {
    return new ImportRow(number, data, naturalKey, action, errors, true);
  }
}
