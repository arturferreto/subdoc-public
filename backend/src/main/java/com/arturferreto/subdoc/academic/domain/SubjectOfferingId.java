package com.arturferreto.subdoc.academic.domain;

import java.util.Optional;

public record SubjectOfferingId(String value) {

  public SubjectOfferingId {
    RecordId.require(value, "subject offering");
  }

  public static SubjectOfferingId of(ClassId classId, SubjectId subjectId) {
    return new SubjectOfferingId(classId.value() + "__" + subjectId.value());
  }

  public static Optional<SubjectOfferingId> parse(String value) {
    return RecordId.isValid(value) ? Optional.of(new SubjectOfferingId(value)) : Optional.empty();
  }

  @Override
  public String toString() {
    return value;
  }
}
