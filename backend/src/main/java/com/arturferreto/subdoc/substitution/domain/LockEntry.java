package com.arturferreto.subdoc.substitution.domain;

import com.arturferreto.subdoc.academic.domain.ClassId;
import com.arturferreto.subdoc.academic.domain.LocalTimeRange;
import com.arturferreto.subdoc.academic.domain.SubjectOfferingId;
import com.arturferreto.subdoc.academic.domain.TimeSlotId;
import com.arturferreto.subdoc.identity.domain.UserId;
import java.util.Objects;

public record LockEntry(
    SubstitutionId substitutionId,
    ScheduleSide side,
    LockRole role,
    UserId teacherId,
    UserId requesterId,
    ClassId classId,
    LocalTimeRange range,
    TimeSlotId timeSlotId,
    String timeSlotName,
    SubstitutionType substitutionType,
    SubjectOfferingId subjectOfferingId,
    boolean confirmed,
    SubstitutionId reliesOnId) {

  public LockEntry {
    Objects.requireNonNull(substitutionId, "substitutionId");
    Objects.requireNonNull(side, "side");
    Objects.requireNonNull(role, "role");
    Objects.requireNonNull(teacherId, "teacherId");
    Objects.requireNonNull(requesterId, "requesterId");
    Objects.requireNonNull(classId, "classId");
    Objects.requireNonNull(range, "range");
    Objects.requireNonNull(timeSlotId, "timeSlotId");
    Objects.requireNonNull(substitutionType, "substitutionType");
    Objects.requireNonNull(subjectOfferingId, "subjectOfferingId");
  }

  public LockEntry relyingOn(SubstitutionId swap) {
    return new LockEntry(
        substitutionId,
        side,
        role,
        teacherId,
        requesterId,
        classId,
        range,
        timeSlotId,
        timeSlotName,
        substitutionType,
        subjectOfferingId,
        confirmed,
        swap);
  }
}
