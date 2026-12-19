package com.arturferreto.subdoc.academic.domain;

import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.Patch;
import java.time.Instant;
import java.util.Objects;

public record Subject(SubjectId id, String name, RecordAudit audit) {

  static final int NAME_MAX_LENGTH = 120;

  public Subject {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(audit, "audit");
  }

  public static Subject create(SubjectId id, String name, UserId by, Instant now) {
    FieldChecks checks = new FieldChecks();
    String checkedName = checks.text("name", name, NAME_MAX_LENGTH);
    checks.validated();
    return new Subject(id, checkedName, RecordAudit.created(by, now));
  }

  public Subject edit(Patch<String> newName, Patch<Boolean> newActive, UserId by, Instant now) {
    FieldChecks checks = new FieldChecks();
    String editedName =
        newName.present() ? checks.text("name", newName.value(), NAME_MAX_LENGTH) : name;
    checks.validated();
    boolean editedActive = newActive.orElse(active());
    if (editedName.equals(name) && editedActive == active()) {
      return this;
    }
    return new Subject(id, editedName, audit.edited(editedActive, by, now));
  }

  public boolean active() {
    return audit.active();
  }

  public UniqueKey uniqueKey() {
    return UniqueKey.subjectName(name);
  }
}
