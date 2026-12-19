package com.arturferreto.subdoc.substitution.adapter.firestore;

import static com.arturferreto.subdoc.platform.firebase.FirestoreCalls.instant;
import static com.arturferreto.subdoc.platform.firebase.FirestoreCalls.timestamp;

import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.substitution.domain.NeededTask;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import com.google.cloud.firestore.DocumentSnapshot;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

final class NeededTaskDocuments {

  static final String COLLECTION = "substitute_needed_tasks";

  private NeededTaskDocuments() {}

  static Map<String, Object> fields(NeededTask task) {
    Map<String, Object> doc = new HashMap<>();
    doc.put(
        "substitution_ids", task.substitutionIds().stream().map(SubstitutionId::value).toList());
    doc.put("versions", task.versions());
    doc.put("leave_id", task.leaveId());
    doc.put("excluded_ids", task.excluded().stream().map(UserId::value).sorted().toList());
    doc.put("created_at", timestamp(task.createdAt()));
    return doc;
  }

  @SuppressWarnings("unchecked")
  static NeededTask task(DocumentSnapshot doc) {
    return new NeededTask(
        doc.getId(),
        ((List<String>) doc.get("substitution_ids")).stream().map(SubstitutionId::new).toList(),
        ((List<Number>) doc.get("versions")).stream().map(Number::longValue).toList(),
        doc.getString("leave_id"),
        ((List<String>) doc.get("excluded_ids"))
            .stream().map(UserId::new).collect(java.util.stream.Collectors.toSet()),
        instant(doc.getTimestamp("created_at")));
  }
}
