package com.arturferreto.subdoc.academic.domain;

import java.util.Optional;

public record CalendarEventId(String value) {

  public CalendarEventId {
    RecordId.require(value, "calendar event");
  }

  public static Optional<CalendarEventId> parse(String value) {
    return RecordId.isValid(value) ? Optional.of(new CalendarEventId(value)) : Optional.empty();
  }

  @Override
  public String toString() {
    return value;
  }
}
