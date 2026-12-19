package com.arturferreto.subdoc.academic.domain;

import com.arturferreto.subdoc.identity.domain.UserId;
import java.time.Instant;
import java.util.Objects;

public record RecordAudit(
    boolean active,
    Instant createdAt,
    UserId createdById,
    Instant updatedAt,
    UserId updatedById,
    long version) {

  public RecordAudit {
    Objects.requireNonNull(createdAt, "createdAt");
    Objects.requireNonNull(updatedAt, "updatedAt");
  }

  public static RecordAudit created(UserId by, Instant now) {
    return new RecordAudit(true, now, by, now, by, 1);
  }

  RecordAudit edited(boolean newActive, UserId by, Instant now) {
    return new RecordAudit(newActive, createdAt, createdById, now, by, version + 1);
  }
}
