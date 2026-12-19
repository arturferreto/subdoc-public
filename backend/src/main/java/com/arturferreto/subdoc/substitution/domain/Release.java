package com.arturferreto.subdoc.substitution.domain;

import com.arturferreto.subdoc.identity.domain.UserId;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

public record Release(
    Kind kind, Person teacher, String reason, Instant at, Person actedBy, UserId requesterId) {

  public enum Kind {
    DECLINED,
    WITHDRAWN
  }

  public Release {
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(teacher, "teacher");
    Objects.requireNonNull(reason, "reason");
    Objects.requireNonNull(at, "at");
    Objects.requireNonNull(requesterId, "requesterId");
  }

  public List<UserId> readerIds() {
    return List.of(requesterId, teacher.id());
  }

  public boolean readableBy(UserId user, boolean admin) {
    return admin || readerIds().contains(user);
  }
}
