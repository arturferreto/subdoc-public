package com.arturferreto.subdoc.substitution.application;

import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import com.arturferreto.subdoc.substitution.domain.Conflict;
import java.util.List;
import java.util.Map;

public class ScheduleConflictException extends DomainException {

  private final List<Conflict> conflicts;
  private final ConflictNames names;

  ScheduleConflictException(List<Conflict> conflicts, ConflictNames names) {
    super(ProblemCode.SCHEDULE_CONFLICT, "The substitution conflicts with other substitutions");
    this.conflicts = List.copyOf(conflicts);
    this.names = names;
  }

  public List<Conflict> conflicts() {
    return conflicts;
  }

  @Override
  public Map<String, Object> extensions() {
    return Map.of("conflicts", names.items(conflicts));
  }
}
