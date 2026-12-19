package com.arturferreto.subdoc.substitution.domain;

import com.arturferreto.subdoc.academic.domain.ClassId;
import com.arturferreto.subdoc.academic.domain.LocalTimeRange;
import com.arturferreto.subdoc.academic.domain.SubjectOfferingId;
import com.arturferreto.subdoc.academic.domain.TimeSlotId;
import com.arturferreto.subdoc.identity.domain.UserId;
import java.time.LocalDate;
import java.util.Objects;

public record Conflict(
    ConflictCode code,
    ScheduleSide side,
    LocalDate date,
    TimeSlotId timeSlotId,
    String timeSlotName,
    LocalTimeRange range,
    UserId teacherId,
    ClassId classId,
    SubstitutionId conflictingSubstitutionId,
    SubjectOfferingId offeringId) {

  public Conflict {
    Objects.requireNonNull(code, "code");
    Objects.requireNonNull(side, "side");
  }
}
