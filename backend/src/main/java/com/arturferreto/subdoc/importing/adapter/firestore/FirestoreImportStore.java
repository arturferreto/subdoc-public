package com.arturferreto.subdoc.importing.adapter.firestore;

import static com.arturferreto.subdoc.platform.firebase.FirestoreCalls.await;
import static com.arturferreto.subdoc.platform.firebase.FirestoreCalls.instant;
import static com.arturferreto.subdoc.platform.firebase.FirestoreCalls.timestamp;

import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.importing.application.port.ImportStore;
import com.arturferreto.subdoc.importing.domain.ImportJob;
import com.arturferreto.subdoc.importing.domain.ImportJob.Status;
import com.arturferreto.subdoc.importing.domain.ImportRow;
import com.arturferreto.subdoc.importing.domain.ImportRow.Action;
import com.arturferreto.subdoc.importing.domain.ImportRow.CellError;
import com.arturferreto.subdoc.importing.domain.ImportType;
import com.google.cloud.firestore.CollectionReference;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.FieldPath;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.Query;
import com.google.cloud.firestore.WriteBatch;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.stereotype.Component;

@Component
class FirestoreImportStore implements ImportStore {

  static final String JOBS = "import_jobs";
  static final String ROWS = "rows";

  private static final int BATCH = 500;

  private final Firestore firestore;

  FirestoreImportStore(Firestore firestore) {
    this.firestore = firestore;
  }

  @Override
  public String newJobId() {
    return firestore.collection(JOBS).document().getId();
  }

  @Override
  public Optional<ImportJob> findJob(String id) {
    DocumentSnapshot doc = await(job(id).get());
    return doc.exists() ? Optional.of(job(doc)) : Optional.empty();
  }

  @Override
  public List<ImportRow> rows(String jobId) {
    return await(rowsOf(jobId).orderBy(FieldPath.documentId()).get()).getDocuments().stream()
        .map(FirestoreImportStore::row)
        .toList();
  }

  @Override
  public Page rows(String jobId, boolean onlyErrors, Integer after, int limit) {
    Query query = onlyErrors ? rowsOf(jobId).whereEqualTo("has_errors", true) : rowsOf(jobId);
    query = query.orderBy(FieldPath.documentId());
    if (after != null) {
      query = query.startAfter(rowId(after));
    }
    List<ImportRow> rows =
        await(query.limit(limit + 1).get()).getDocuments().stream()
            .map(FirestoreImportStore::row)
            .toList();
    if (rows.size() <= limit) {
      return new Page(rows, null);
    }
    List<ImportRow> page = rows.subList(0, limit);
    return new Page(page, page.getLast().number());
  }

  @Override
  public void save(ImportJob job, List<ImportRow> rows) {
    WriteBatch batch = firestore.batch();
    int writes = 0;
    for (ImportRow row : rows) {
      batch.set(rowsOf(job.id()).document(rowId(row.number())), row(row, job.expiresAt()));
      if (++writes == BATCH - 1) {
        await(batch.commit());
        batch = firestore.batch();
        writes = 0;
      }
    }
    batch.set(job(job.id()), job(job));
    await(batch.commit());
  }

  @Override
  public boolean claim(ImportJob read, ImportJob confirmed) {
    DocumentReference ref = job(read.id());
    return await(
        firestore.runTransaction(
            tx -> {
              ImportJob stored = job(await(tx.get(ref)));
              if (stored.status() != read.status()
                  || !stored.updatedAt().equals(read.updatedAt())) {
                return false;
              }
              tx.set(ref, job(confirmed));
              return true;
            }));
  }

  private DocumentReference job(String id) {
    return firestore.collection(JOBS).document(id);
  }

  private CollectionReference rowsOf(String jobId) {
    return job(jobId).collection(ROWS);
  }

  private static String rowId(int number) {
    return "%08d".formatted(number);
  }

  private static Map<String, Object> job(ImportJob job) {
    Map<String, Object> doc = new HashMap<>();
    doc.put("import_type", job.type().name());
    doc.put("status", job.status().name());
    doc.put("file_name", job.fileName());
    doc.put("total_rows", job.totalRows());
    doc.put("error_rows", job.errorRows());
    doc.put("new_rows", job.newRows());
    doc.put("update_rows", job.updateRows());
    doc.put("persisted_rows", job.persistedRows());
    doc.put("confirm_key", job.confirmKey());
    doc.put("created_by_id", job.createdById().value());
    doc.put("created_at", timestamp(job.createdAt()));
    doc.put("updated_at", timestamp(job.updatedAt()));
    doc.put("expires_at", timestamp(job.expiresAt()));
    return doc;
  }

  private static ImportJob job(DocumentSnapshot doc) {
    return new ImportJob(
        doc.getId(),
        ImportType.valueOf(doc.getString("import_type")),
        Status.valueOf(doc.getString("status")),
        doc.getString("file_name"),
        count(doc, "total_rows"),
        count(doc, "error_rows"),
        count(doc, "new_rows"),
        count(doc, "update_rows"),
        count(doc, "persisted_rows"),
        doc.getString("confirm_key"),
        new UserId(doc.getString("created_by_id")),
        instant(doc.getTimestamp("created_at")),
        instant(doc.getTimestamp("updated_at")));
  }

  private static int count(DocumentSnapshot doc, String field) {
    return doc.getLong(field).intValue();
  }

  private static Map<String, Object> row(ImportRow row, Instant expiresAt) {
    Map<String, Object> doc = new HashMap<>();
    doc.put("row_number", row.number());
    doc.put("data", new HashMap<>(row.data()));
    doc.put("natural_key", row.naturalKey());
    doc.put("action", row.action() == null ? null : row.action().name());
    doc.put(
        "errors",
        row.errors().stream()
            .map(e -> Map.of("column", e.column(), "code", e.code(), "message", e.message()))
            .toList());
    doc.put("has_errors", !row.valid());
    doc.put("persisted", row.persisted());
    doc.put("expires_at", timestamp(expiresAt));
    return doc;
  }

  @SuppressWarnings("unchecked")
  private static ImportRow row(DocumentSnapshot doc) {
    Map<String, String> data = new HashMap<>();
    ((Map<String, Object>) doc.get("data"))
        .forEach((column, value) -> data.put(column, (String) value));
    List<CellError> errors =
        ((List<Map<String, Object>>) doc.get("errors"))
            .stream()
                .map(
                    e ->
                        new CellError(
                            (String) e.get("column"),
                            (String) e.get("code"),
                            (String) e.get("message")))
                .toList();
    String action = doc.getString("action");
    return new ImportRow(
        doc.getLong("row_number").intValue(),
        data,
        doc.getString("natural_key"),
        action == null ? null : Action.valueOf(action),
        errors,
        Boolean.TRUE.equals(doc.getBoolean("persisted")));
  }
}
