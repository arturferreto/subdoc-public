package com.arturferreto.subdoc.importing.application.port;

import com.arturferreto.subdoc.importing.domain.ImportJob;
import com.arturferreto.subdoc.importing.domain.ImportRow;
import java.util.List;
import java.util.Optional;

public interface ImportStore {

  String newJobId();

  Optional<ImportJob> findJob(String id);

  List<ImportRow> rows(String jobId);

  Page rows(String jobId, boolean onlyErrors, Integer after, int limit);

  void save(ImportJob job, List<ImportRow> rows);

  boolean claim(ImportJob read, ImportJob confirmed);

  record Page(List<ImportRow> rows, Integer next) {}
}
