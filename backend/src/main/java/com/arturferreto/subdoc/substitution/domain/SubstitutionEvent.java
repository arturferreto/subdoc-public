package com.arturferreto.subdoc.substitution.domain;

import com.arturferreto.subdoc.identity.domain.UserId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

public record SubstitutionEvent(
    SubstitutionId substitutionId,
    UserId userId,
    UserId actingForId,
    SubstitutionEventType type,
    String description,
    Map<String, Object> metadata,
    Instant createdAt) {

  public SubstitutionEvent {
    Objects.requireNonNull(substitutionId, "substitutionId");
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(description, "description");
    Objects.requireNonNull(createdAt, "createdAt");
    metadata = Collections.unmodifiableMap(new HashMap<>(metadata));
  }

  public static SubstitutionEvent created(Substitution substitution) {
    return new SubstitutionEvent(
        substitution.id(),
        substitution.createdBy().id(),
        null,
        SubstitutionEventType.CREATED,
        "Substitution created",
        Map.of("to_status", substitution.status().name()),
        substitution.createdAt());
  }

  public static SubstitutionEvent cancelled(Substitution before, Substitution after) {
    Cancellation cancellation = after.cancellation();
    return new SubstitutionEvent(
        after.id(),
        cancellation.by().id(),
        null,
        SubstitutionEventType.CANCELLED,
        "Substitution cancelled",
        Map.of(
            "from_status", before.status().name(),
            "to_status", after.status().name(),
            "reason", cancellation.reason()),
        cancellation.at());
  }

  public static List<SubstitutionEvent> edited(Edited edited) {
    Substitution after = edited.after();
    List<SubstitutionEvent> events = new ArrayList<>();
    if (edited.relevant() || edited.justificationChanged()) {
      events.add(
          event(
              after,
              SubstitutionEventType.UPDATED,
              "Substitution updated",
              Map.of(
                  "from_status", edited.before().status().name(),
                  "to_status", after.status().name(),
                  "changed_fields", edited.changedFields())));
    }
    if (edited.substituteChanged()) {
      Map<String, Object> metadata = new HashMap<>();
      metadata.put("previous_substitute_id", id(edited.before().substitute()));
      metadata.put("substitute_id", id(after.substitute()));
      metadata.put("from_status", edited.before().status().name());
      metadata.put("to_status", after.status().name());
      events.add(
          event(after, SubstitutionEventType.SUBSTITUTE_CHANGED, "Substitute changed", metadata));
    }
    if (edited.justificationChanged()) {
      events.add(
          event(
              after,
              SubstitutionEventType.JUSTIFICATION_UPDATED,
              "Justification updated",
              Map.of()));
    }
    if (edited.requiresReconfirmation()) {
      events.add(
          event(
              after,
              SubstitutionEventType.RECONFIRMATION_REQUIRED,
              "A new acceptance is required",
              Map.of("from_status", edited.before().status().name())));
    }
    return events;
  }

  private static String id(Person person) {
    return person == null ? null : person.id().value();
  }

  private static SubstitutionEvent event(
      Substitution after,
      SubstitutionEventType type,
      String description,
      Map<String, Object> metadata) {
    return new SubstitutionEvent(
        after.id(), after.updatedById(), null, type, description, metadata, after.updatedAt());
  }

  public static SubstitutionEvent accepted(Substitution before, Substitution after) {
    Person by = after.confirmation().by();
    return new SubstitutionEvent(
        after.id(),
        by.id(),
        by.id().equals(before.substitute().id()) ? null : before.substitute().id(),
        SubstitutionEventType.SUBSTITUTE_ACCEPTED,
        "Substitute accepted",
        Map.of("from_status", before.status().name(), "to_status", after.status().name()),
        after.updatedAt());
  }

  public static SubstitutionEvent volunteered(Substitution before, Substitution after) {
    return event(
        after,
        SubstitutionEventType.SUBSTITUTE_VOLUNTEERED,
        "Substitute volunteered",
        Map.of(
            "from_status",
            before.status().name(),
            "to_status",
            after.status().name(),
            "substitute_id",
            after.substitute().id().value()));
  }

  public static SubstitutionEvent released(Substitution before, Released released) {
    Release release = released.release();
    Map<String, Object> metadata = new HashMap<>();
    metadata.put("from_status", before.status().name());
    metadata.put("to_status", released.substitution().status().name());
    metadata.put("previous_substitute_id", release.teacher().id().value());
    metadata.put("reason", release.reason());
    return new SubstitutionEvent(
        before.id(),
        release.actedBy() == null ? release.teacher().id() : release.actedBy().id(),
        release.actedBy() == null ? null : release.teacher().id(),
        release.kind() == Release.Kind.DECLINED
            ? SubstitutionEventType.SUBSTITUTE_DECLINED
            : SubstitutionEventType.SUBSTITUTE_WITHDRAWN,
        release.kind() == Release.Kind.DECLINED ? "Substitute declined" : "Substitute withdrew",
        metadata,
        release.at());
  }

  public static SubstitutionEvent userDeactivated(Substitution before, Substitution after) {
    Map<String, Object> metadata = new HashMap<>();
    metadata.put("from_status", before.status().name());
    metadata.put("to_status", after.status().name());
    metadata.put("cause", "USER_DEACTIVATED");
    boolean cancelled = after.status() == SubstitutionStatus.CANCELLED;
    if (!cancelled) {
      metadata.put("previous_substitute_id", id(before.substitute()));
      metadata.put("substitute_id", null);
    }
    return event(
        after,
        cancelled ? SubstitutionEventType.CANCELLED : SubstitutionEventType.SUBSTITUTE_CHANGED,
        cancelled ? "Substitution cancelled: requester deactivated" : "Substitute deactivated",
        metadata);
  }

  public static SubstitutionEvent completed(Substitution before, Substitution after) {
    return new SubstitutionEvent(
        after.id(),
        null,
        null,
        SubstitutionEventType.COMPLETED,
        "Substitution completed",
        Map.of("from_status", before.status().name(), "to_status", after.status().name()),
        after.updatedAt());
  }

  public static SubstitutionEvent reviewRequired(Substitution after, UserId actorId) {
    return new SubstitutionEvent(
        after.id(),
        actorId,
        null,
        SubstitutionEventType.REVIEW_REQUIRED,
        "Review required",
        Map.of("review_reason_code", after.review().reason().name()),
        after.review().flaggedAt());
  }

  public static SubstitutionEvent reviewResolved(Substitution after, UserId actorId, Instant at) {
    return new SubstitutionEvent(
        after.id(),
        actorId,
        null,
        SubstitutionEventType.REVIEW_RESOLVED,
        "Review resolved",
        Map.of(),
        at);
  }

  public static SubstitutionEvent reopened(Substitution before, Substitution after) {
    Cancellation cancellation = before.cancellation();
    Map<String, Object> metadata = new HashMap<>();
    metadata.put("from_status", before.status().name());
    metadata.put("to_status", after.status().name());
    metadata.put("cancelled_at", cancellation.at().toString());
    metadata.put(
        "cancelled_by_id", cancellation.by() == null ? null : cancellation.by().id().value());
    metadata.put("cancelled_by_name", cancellation.by() == null ? null : cancellation.by().name());
    metadata.put("cancellation_reason", cancellation.reason());
    metadata.put("substitute_dropped", before.substitute() != null && after.substitute() == null);
    return new SubstitutionEvent(
        after.id(),
        after.reopening().by().id(),
        null,
        SubstitutionEventType.REOPENED,
        "Substitution reopened",
        metadata,
        after.reopening().at());
  }
}
