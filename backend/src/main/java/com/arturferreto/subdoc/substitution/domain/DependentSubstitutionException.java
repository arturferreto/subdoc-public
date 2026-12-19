package com.arturferreto.subdoc.substitution.domain;

import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class DependentSubstitutionException extends DomainException {

  private final List<DependentRef> dependents;

  public DependentSubstitutionException(List<DependentRef> dependents) {
    super(
        ProblemCode.DEPENDENT_SUBSTITUTION_EXISTS,
        "Another substitution depends on this swap; resolve it first");
    this.dependents = List.copyOf(dependents);
  }

  public List<DependentRef> dependents() {
    return dependents;
  }

  @Override
  public Map<String, Object> extensions() {
    return Map.of(
        "conflicts", dependents.stream().map(DependentSubstitutionException::item).toList());
  }

  public static Map<String, Object> item(DependentRef ref) {
    Map<String, Object> item = new HashMap<>();
    item.put("code", ConflictCode.DEPENDENT_SUBSTITUTION.name());
    item.put("side", ref.side().name());
    item.put("message", "Substitution " + ref.substitutionId().value() + " depends on this swap");
    item.put("date", ref.date().toString());
    item.put("time_slot_id", null);
    item.put("time_slot_name", null);
    item.put("start_time", ref.range().start().toString());
    item.put("end_time", ref.range().end().toString());
    item.put("teacher_id", ref.teacherId().value());
    item.put("teacher_name", ref.teacherName());
    item.put("class_id", null);
    item.put("class_name", ref.className());
    item.put("subject_name", null);
    item.put("conflicting_substitution_id", ref.substitutionId().value());
    return item;
  }
}
