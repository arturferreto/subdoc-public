package com.arturferreto.subdoc.substitution.domain;

import com.arturferreto.subdoc.academic.domain.LocalTimeRange;
import com.arturferreto.subdoc.academic.domain.Shift;
import com.arturferreto.subdoc.academic.domain.TimeSlot;
import com.arturferreto.subdoc.academic.domain.TimeSlotId;
import java.util.Objects;

public record TimeSlotSnapshot(
    TimeSlotId timeSlotId, String name, Shift shift, LocalTimeRange range, int order) {

  public TimeSlotSnapshot {
    Objects.requireNonNull(timeSlotId, "timeSlotId");
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(shift, "shift");
    Objects.requireNonNull(range, "range");
  }

  public static TimeSlotSnapshot of(TimeSlot slot) {
    return new TimeSlotSnapshot(slot.id(), slot.name(), slot.shift(), slot.range(), slot.order());
  }
}
