package com.arturferreto.subdoc.importing.application;

import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.importing.application.port.ImportStore;
import com.arturferreto.subdoc.importing.application.port.ImportStore.Page;
import com.arturferreto.subdoc.importing.domain.CsvFile;
import com.arturferreto.subdoc.importing.domain.CsvFile.Line;
import com.arturferreto.subdoc.importing.domain.ImportJob;
import com.arturferreto.subdoc.importing.domain.ImportJob.Status;
import com.arturferreto.subdoc.importing.domain.ImportRow;
import com.arturferreto.subdoc.importing.domain.ImportRow.Action;
import com.arturferreto.subdoc.importing.domain.ImportRow.CellError;
import com.arturferreto.subdoc.importing.domain.ImportTexts;
import com.arturferreto.subdoc.importing.domain.ImportType;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ManageImports {

  public static final int PREVIEW_ROWS = 20;

  static final int DEFAULT_LIMIT = 20;
  static final int MAX_LIMIT = 100;

  static final int CHUNK = 100;

  static final Duration ABANDONED = Duration.ofMinutes(5);

  private static final Logger log = LoggerFactory.getLogger(ManageImports.class);

  private static final Pattern ID = Pattern.compile("[A-Za-z0-9_-]{1,64}");

  public record JobView(ImportJob job, List<ImportRow> preview) {}

  private final ImportStore store;
  private final Map<ImportType, Importer> importers = new EnumMap<>(ImportType.class);
  private final Clock clock;

  public ManageImports(ImportStore store, List<Importer> importers, Clock clock) {
    this.store = store;
    importers.forEach(importer -> this.importers.put(importer.type(), importer));
    this.clock = clock;
  }

  public JobView start(CurrentUser actor, String importType, String fileName, byte[] content) {
    Importer importer = importer(importType);
    if (content == null || content.length == 0) {
      throw DomainException.invalid(
          "file", FieldErrorCode.REQUIRED, ImportTexts.text("file.empty"));
    }
    List<Line> lines = CsvFile.read(content, importer.columns());
    String jobId = store.newJobId();
    List<RowPlan> plans = importer.plan(actor, jobId, lines.stream().map(Line::cells).toList());
    List<ImportRow> rows = new ArrayList<>();
    for (int i = 0; i < lines.size(); i++) {
      rows.add(row(lines.get(i).number(), lines.get(i).cells(), plans.get(i), false));
    }
    ImportJob job =
        ImportJob.validated(jobId, importer.type(), fileName, rows, actor.id(), clock.instant());
    store.save(job, rows);
    return new JobView(job, preview(rows));
  }

  public JobView job(String id) {
    return new JobView(require(id), store.rows(id, false, null, PREVIEW_ROWS).rows());
  }

  public Page rows(String id, boolean onlyErrors, String cursor, String limit) {
    require(id);
    Integer after = null;
    int size = DEFAULT_LIMIT;
    try {
      after = cursor == null ? null : Integer.valueOf(cursor);
    } catch (NumberFormatException e) {
      throw DomainException.invalid(
          "cursor", FieldErrorCode.INVALID_VALUE, "Use the next_cursor given");
    }
    try {
      size = limit == null ? DEFAULT_LIMIT : Integer.parseInt(limit);
    } catch (NumberFormatException e) {
      size = 0;
    }
    if (size < 1 || size > MAX_LIMIT) {
      throw DomainException.invalid(
          "limit", FieldErrorCode.INVALID_VALUE, "From 1 to " + MAX_LIMIT);
    }
    return store.rows(id, onlyErrors, after, size);
  }

  public JobView confirm(CurrentUser actor, String id, String idempotencyKey) {
    Instant now = clock.instant();
    ImportJob job = require(id);
    if (job.status() == Status.COMPLETED
        && idempotencyKey != null
        && idempotencyKey.equals(job.confirmKey())) {
      return job(id);
    }
    boolean abandoned =
        job.status() == Status.CONFIRMED && job.updatedAt().isBefore(now.minus(ABANDONED));
    if (job.status() == Status.COMPLETED || (job.status() == Status.CONFIRMED && !abandoned)) {
      throw new DomainException(
          ProblemCode.INVALID_STATUS_TRANSITION, "The import is " + job.status());
    }
    List<ImportRow> rows = new ArrayList<>(store.rows(id));
    ImportJob current = job.with(Status.CONFIRMED, rows, idempotencyKey, now);
    if (!store.claim(job, current)) {
      throw new DomainException(
          ProblemCode.INVALID_STATUS_TRANSITION, "Another confirmation is writing the import");
    }
    Status released = job.status() == Status.VALIDATED ? Status.VALIDATED : Status.FAILED;
    List<Integer> open = new ArrayList<>();
    for (int i = 0; i < rows.size(); i++) {
      if (!rows.get(i).persisted()) {
        open.add(i);
      }
    }
    List<RowPlan> plans;
    try {
      plans =
          importers
              .get(job.type())
              .plan(actor, id, open.stream().map(i -> rows.get(i).data()).toList());
    } catch (RuntimeException e) {
      release(job.with(released, rows, job.confirmKey(), clock.instant()), List.of(), e);
      throw e;
    }
    List<ImportRow> checked = new ArrayList<>();
    for (int k = 0; k < open.size(); k++) {
      ImportRow before = rows.get(open.get(k));
      rows.set(open.get(k), row(before.number(), before.data(), plans.get(k), false));
      checked.add(rows.get(open.get(k)));
    }
    if (checked.stream().anyMatch(row -> !row.valid())) {
      store.save(job.with(released, rows, job.confirmKey(), clock.instant()), checked);
      throw new DomainException(
          ProblemCode.IMPORT_HAS_ERRORS, "The file has invalid lines; nothing was written");
    }
    current = current.with(Status.CONFIRMED, rows, idempotencyKey, clock.instant());
    store.save(current, checked);
    List<ImportRow> written = new ArrayList<>();
    try {
      for (int k = 0; k < open.size(); k++) {
        if (plans.get(k).action() == Action.SKIP) {
          continue;
        }
        plans.get(k).write().run();
        int index = open.get(k);
        rows.set(index, rows.get(index).written());
        written.add(rows.get(index));
        if (written.size() == CHUNK) {
          current = current.with(Status.CONFIRMED, rows, idempotencyKey, clock.instant());
          store.save(current, written);
          written.clear();
        }
      }
      current = current.with(Status.COMPLETED, rows, idempotencyKey, clock.instant());
      store.save(current, written);
      return new JobView(current, preview(rows));
    } catch (RuntimeException e) {
      release(current.with(Status.FAILED, rows, idempotencyKey, clock.instant()), written, e);
      log.warn("Import {} stopped; confirming it again continues", id, e);
      throw e;
    }
  }

  private void release(ImportJob job, List<ImportRow> rows, RuntimeException cause) {
    try {
      store.save(job, rows);
    } catch (RuntimeException saving) {
      cause.addSuppressed(saving);
    }
  }

  public String template(String importType) {
    Importer importer = importer(importType);
    return "\uFEFF"
        + String.join(";", importer.columns())
        + "\r\n"
        + String.join(";", importer.example())
        + "\r\n";
  }

  private Importer importer(String importType) {
    if (importType == null || importType.isBlank()) {
      throw DomainException.invalid(
          "import_type", FieldErrorCode.REQUIRED, ImportTexts.text("type.required"));
    }
    return Arrays.stream(ImportType.values())
        .filter(type -> type.name().equals(importType))
        .findFirst()
        .map(importers::get)
        .orElseThrow(
            () ->
                DomainException.invalid(
                    "import_type", FieldErrorCode.INVALID_VALUE, ImportTexts.text("type.invalid")));
  }

  private ImportJob require(String id) {
    return Optional.ofNullable(id)
        .filter(value -> ID.matcher(value).matches())
        .flatMap(store::findJob)
        .orElseThrow(() -> new DomainException(ProblemCode.NOT_FOUND, "The import does not exist"));
  }

  private static ImportRow row(
      int number, Map<String, String> data, RowPlan plan, boolean persisted) {
    List<String> cut =
        data.entrySet().stream()
            .filter(cell -> cell.getValue() != null && cell.getValue().length() > CsvFile.MAX_CELL)
            .map(Map.Entry::getKey)
            .toList();
    if (cut.isEmpty()) {
      return new ImportRow(
          number, data, plan.naturalKey(), plan.action(), plan.errors(), persisted);
    }
    List<CellError> errors = new ArrayList<>();
    plan.errors().stream().filter(error -> !cut.contains(error.column())).forEach(errors::add);
    cut.forEach(column -> errors.add(RowPlan.error(column, FieldErrorCode.MAX_LENGTH.name())));
    return new ImportRow(number, data, null, null, errors, persisted);
  }

  private static List<ImportRow> preview(List<ImportRow> rows) {
    return List.copyOf(rows.subList(0, Math.min(PREVIEW_ROWS, rows.size())));
  }
}
