package com.arturferreto.subdoc.academic.domain;

import java.util.Optional;

public record AcademicTermId(String value) {

  public AcademicTermId {
    RecordId.require(value, "academic term");
  }

  public static AcademicTermId of(int year, int semester) {
    return new AcademicTermId(year + "_" + semester);
  }

  public static Optional<AcademicTermId> parse(String value) {
    return RecordId.isValid(value) ? Optional.of(new AcademicTermId(value)) : Optional.empty();
  }

  @Override
  public String toString() {
    return value;
  }
}
