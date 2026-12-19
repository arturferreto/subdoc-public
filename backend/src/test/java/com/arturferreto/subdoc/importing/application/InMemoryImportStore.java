package com.arturferreto.subdoc.importing.application;

import com.arturferreto.subdoc.importing.application.port.ImportStore;
import com.arturferreto.subdoc.importing.domain.ImportJob;
import com.arturferreto.subdoc.importing.domain.ImportRow;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

public class InMemoryImportStore implements ImportStore {

  private final Map<String, ImportJob> jobs = new HashMap<>();
  private final Map<String, TreeMap<Integer, ImportRow>> rows = new HashMap<>();
  private int ids;

  @Override
  public synchronized String newJobId() {
    return "job" + ++ids;
  }

  @Override
  public synchronized Optional<ImportJob> findJob(String id) {
    return Optional.ofNullable(jobs.get(id));
  }

  @Override
  public synchronized List<ImportRow> rows(String jobId) {
    return List.copyOf(rows.getOrDefault(jobId, new TreeMap<>()).values());
  }

  @Override
  public synchronized Page rows(String jobId, boolean onlyErrors, Integer after, int limit) {
    List<ImportRow> matching =
        rows(jobId).stream()
            .filter(row -> after == null || row.number() > after)
            .filter(row -> !onlyErrors || !row.valid())
            .toList();
    if (matching.size() <= limit) {
      return new Page(matching, null);
    }
    List<ImportRow> page = matching.subList(0, limit);
    return new Page(page, page.getLast().number());
  }

  @Override
  public synchronized void save(ImportJob job, List<ImportRow> changed) {
    jobs.put(job.id(), job);
    changed.forEach(
        row -> rows.computeIfAbsent(job.id(), id -> new TreeMap<>()).put(row.number(), row));
  }

  @Override
  public synchronized boolean claim(ImportJob read, ImportJob confirmed) {
    ImportJob stored = jobs.get(read.id());
    if (stored.status() != read.status() || !stored.updatedAt().equals(read.updatedAt())) {
      return false;
    }
    jobs.put(read.id(), confirmed);
    return true;
  }
}
