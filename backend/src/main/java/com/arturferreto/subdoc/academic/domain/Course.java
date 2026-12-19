package com.arturferreto.subdoc.academic.domain;

import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.Patch;
import java.time.Instant;
import java.util.Objects;

public record Course(CourseId id, String name, String acronym, RecordAudit audit) {

  static final int NAME_MAX_LENGTH = 120;
  static final int ACRONYM_MAX_LENGTH = 20;

  public Course {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(acronym, "acronym");
    Objects.requireNonNull(audit, "audit");
  }

  public static Course create(CourseId id, String name, String acronym, UserId by, Instant now) {
    FieldChecks checks = new FieldChecks();
    String checkedName = checks.text("name", name, NAME_MAX_LENGTH);
    String checkedAcronym = checks.text("acronym", acronym, ACRONYM_MAX_LENGTH);
    checks.validated();
    return new Course(id, checkedName, checkedAcronym, RecordAudit.created(by, now));
  }

  public Course edit(
      Patch<String> newName,
      Patch<String> newAcronym,
      Patch<Boolean> newActive,
      UserId by,
      Instant now) {
    FieldChecks checks = new FieldChecks();
    String editedName =
        newName.present() ? checks.text("name", newName.value(), NAME_MAX_LENGTH) : name;
    String editedAcronym =
        newAcronym.present()
            ? checks.text("acronym", newAcronym.value(), ACRONYM_MAX_LENGTH)
            : acronym;
    checks.validated();
    boolean editedActive = newActive.orElse(active());
    if (editedName.equals(name) && editedAcronym.equals(acronym) && editedActive == active()) {
      return this;
    }
    return new Course(id, editedName, editedAcronym, audit.edited(editedActive, by, now));
  }

  public boolean active() {
    return audit.active();
  }

  public UniqueKey uniqueKey() {
    return UniqueKey.courseAcronym(acronym);
  }
}
