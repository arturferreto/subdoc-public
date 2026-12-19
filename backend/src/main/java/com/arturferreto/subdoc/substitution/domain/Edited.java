package com.arturferreto.subdoc.substitution.domain;

import java.util.List;

public record Edited(
    Substitution before,
    Substitution after,
    List<String> changedFields,
    boolean justificationChanged,
    boolean substituteChanged) {

  public Edited {
    changedFields = List.copyOf(changedFields);
  }

  public boolean changed() {
    return relevant() || justificationChanged || substituteChanged;
  }

  public boolean relevant() {
    return !changedFields.isEmpty();
  }

  public boolean requiresReconfirmation() {
    return (before.status() == SubstitutionStatus.CONFIRMED
            || before.status() == SubstitutionStatus.COMPLETED)
        && after.status() == SubstitutionStatus.WAITING_CONFIRMATION;
  }
}
