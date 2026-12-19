package com.arturferreto.subdoc.academic.domain;

import java.time.LocalTime;
import java.util.Objects;

public record LocalTimeRange(LocalTime start, LocalTime end) {

  public LocalTimeRange {
    Objects.requireNonNull(start, "start");
    Objects.requireNonNull(end, "end");
    if (!start.isBefore(end)) {
      throw new IllegalArgumentException("The start must come before the end");
    }
  }

  public boolean overlaps(LocalTimeRange other) {
    return start.isBefore(other.end) && other.start.isBefore(end);
  }

  public boolean contains(LocalTimeRange other) {
    return !other.start.isBefore(start) && !other.end.isAfter(end);
  }
}
