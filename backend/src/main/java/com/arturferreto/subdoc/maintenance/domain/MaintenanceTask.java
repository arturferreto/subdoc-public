package com.arturferreto.subdoc.maintenance.domain;

import com.arturferreto.subdoc.identity.domain.UserId;
import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

public record MaintenanceTask(
    String id,
    Type type,
    List<Selector> selectors,
    UserId userId,
    Status status,
    UserId createdById,
    Instant createdAt,
    long reviewFlaggedCount) {

  public enum Type {
    REVALIDATE,
    DEACTIVATION_CASCADE
  }

  public enum Status {
    PENDING,
    DONE
  }

  public MaintenanceTask {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(createdById, "createdById");
    Objects.requireNonNull(createdAt, "createdAt");
    selectors = List.copyOf(selectors);
    if ((type == Type.DEACTIVATION_CASCADE) != (userId != null)) {
      throw new IllegalArgumentException("A cascade, and only a cascade, has its user");
    }
  }

  public static MaintenanceTask revalidation(
      List<Selector> selectors, UserId createdById, Instant now) {
    return new MaintenanceTask(
        UUID.randomUUID().toString(),
        Type.REVALIDATE,
        selectors,
        null,
        Status.PENDING,
        createdById,
        now,
        0);
  }

  public static MaintenanceTask cascade(UserId deactivated, UserId createdById, Instant now) {
    return new MaintenanceTask(
        UUID.randomUUID().toString(),
        Type.DEACTIVATION_CASCADE,
        List.of(),
        deactivated,
        Status.PENDING,
        createdById,
        now,
        0);
  }

  public MaintenanceTask done(long flagged) {
    return new MaintenanceTask(
        id, type, selectors, userId, Status.DONE, createdById, createdAt, flagged);
  }
}
