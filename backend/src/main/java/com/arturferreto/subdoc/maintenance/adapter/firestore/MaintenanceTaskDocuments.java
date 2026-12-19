package com.arturferreto.subdoc.maintenance.adapter.firestore;

import static com.arturferreto.subdoc.platform.firebase.FirestoreCalls.instant;
import static com.arturferreto.subdoc.platform.firebase.FirestoreCalls.timestamp;

import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.maintenance.domain.MaintenanceTask;
import com.arturferreto.subdoc.maintenance.domain.Selector;
import com.google.cloud.firestore.DocumentSnapshot;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class MaintenanceTaskDocuments {

  public static final String MAINTENANCE_TASKS = "maintenance_tasks";

  private MaintenanceTaskDocuments() {}

  public static Map<String, Object> fields(MaintenanceTask task) {
    Map<String, Object> doc = new HashMap<>();
    doc.put("type", task.type().name());
    Map<String, Object> params = new HashMap<>();
    params.put(
        "selectors", task.selectors().stream().map(MaintenanceTaskDocuments::selector).toList());
    params.put("user_id", task.userId() == null ? null : task.userId().value());
    doc.put("params", params);
    doc.put("status", task.status().name());
    doc.put("next_attempt_at", timestamp(task.createdAt()));
    doc.put("created_by_id", task.createdById().value());
    doc.put("created_at", timestamp(task.createdAt()));
    doc.put("result", Map.of("review_flagged_count", task.reviewFlaggedCount()));
    doc.put(
        "expires_at",
        task.status() == MaintenanceTask.Status.DONE
            ? timestamp(task.createdAt().atZone(ZoneOffset.UTC).plusMonths(12).toInstant())
            : null);
    return doc;
  }

  @SuppressWarnings("unchecked")
  public static MaintenanceTask task(DocumentSnapshot doc) {
    Map<String, Object> params = (Map<String, Object>) doc.get("params");
    List<Map<String, Object>> selectors =
        (List<Map<String, Object>>) params.getOrDefault("selectors", List.of());
    String userId = (String) params.get("user_id");
    Map<String, Object> result = (Map<String, Object>) doc.get("result");
    return new MaintenanceTask(
        doc.getId(),
        MaintenanceTask.Type.valueOf(doc.getString("type")),
        selectors.stream().map(MaintenanceTaskDocuments::selector).toList(),
        userId == null ? null : new UserId(userId),
        MaintenanceTask.Status.valueOf(doc.getString("status")),
        new UserId(doc.getString("created_by_id")),
        instant(doc.getTimestamp("created_at")),
        result == null ? 0 : ((Number) result.get("review_flagged_count")).longValue());
  }

  @SuppressWarnings("unchecked")
  private static Selector selector(Map<String, Object> map) {
    Map<Selector.Field, Set<String>> criteria = new EnumMap<>(Selector.Field.class);
    ((Map<String, List<String>>) map.get("criteria"))
        .forEach(
            (field, values) -> criteria.put(Selector.Field.valueOf(field), Set.copyOf(values)));
    return new Selector(criteria, date((String) map.get("from")), date((String) map.get("to")));
  }

  private static LocalDate date(String text) {
    return text == null ? null : LocalDate.parse(text);
  }

  private static Map<String, Object> selector(Selector selector) {
    Map<String, Object> criteria = new HashMap<>();
    selector.criteria().forEach((field, values) -> criteria.put(field.name(), List.copyOf(values)));
    Map<String, Object> map = new HashMap<>();
    map.put("criteria", criteria);
    map.put("from", text(selector.from()));
    map.put("to", text(selector.to()));
    return map;
  }

  private static String text(LocalDate date) {
    return date == null ? null : date.toString();
  }
}
