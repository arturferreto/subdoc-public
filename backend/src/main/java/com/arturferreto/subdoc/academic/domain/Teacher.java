package com.arturferreto.subdoc.academic.domain;

import com.arturferreto.subdoc.identity.domain.Eligibility;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.UserId;
import java.util.Objects;

public record Teacher(UserId id, String name, Role role, boolean active, long activeScheduleCount) {

  public Teacher {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(role, "role");
  }

  public Teacher(UserId id, boolean active) {
    this(id, id.value(), Role.TEACHER, active, 0);
  }

  public Teacher withLessons(int delta) {
    return new Teacher(id, name, role, active, Math.max(0, activeScheduleCount + delta));
  }

  public boolean hasSchedule() {
    return Eligibility.hasSchedule(activeScheduleCount);
  }

  public boolean canSubstitute() {
    return Eligibility.canSubstitute(active, role, activeScheduleCount);
  }
}
