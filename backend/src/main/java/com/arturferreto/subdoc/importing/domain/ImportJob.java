package com.arturferreto.subdoc.importing.domain;

import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.importing.domain.ImportRow.Action;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

public record ImportJob(
    String id,
    ImportType type,
    Status status,
    String fileName,
    int totalRows,
    int errorRows,
    int newRows,
    int updateRows,
    int persistedRows,
    String confirmKey,
    UserId createdById,
    Instant createdAt,
    Instant updatedAt) {

  public static final Duration RETENTION = Duration.ofDays(30);

  public enum Status {
    VALIDATED,
    CONFIRMED,
    COMPLETED,
    FAILED
  }

  public static ImportJob validated(
      String id, ImportType type, String fileName, List<ImportRow> rows, UserId by, Instant now) {
    return new ImportJob(id, type, Status.VALIDATED, fileName, 0, 0, 0, 0, 0, null, by, now, now)
        .with(Status.VALIDATED, rows, null, now);
  }

  public ImportJob with(Status newStatus, List<ImportRow> rows, String newConfirmKey, Instant now) {
    return new ImportJob(
        id,
        type,
        newStatus,
        fileName,
        rows.size(),
        (int) rows.stream().filter(row -> !row.valid()).count(),
        (int) rows.stream().filter(row -> row.action() == Action.CREATE).count(),
        (int) rows.stream().filter(row -> row.action() == Action.UPDATE).count(),
        (int) rows.stream().filter(ImportRow::persisted).count(),
        newConfirmKey,
        createdById,
        createdAt,
        now);
  }

  public Instant expiresAt() {
    return createdAt.plus(RETENTION);
  }
}
