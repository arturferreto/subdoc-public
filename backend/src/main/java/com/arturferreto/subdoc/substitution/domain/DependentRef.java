package com.arturferreto.subdoc.substitution.domain;

import com.arturferreto.subdoc.academic.domain.LocalTimeRange;
import com.arturferreto.subdoc.identity.domain.UserId;
import java.time.LocalDate;
import java.util.Objects;

public record DependentRef(
    SubstitutionId substitutionId,
    UserId teacherId,
    String teacherName,
    UserId requesterId,
    String requesterName,
    UserId substituteId,
    String substituteName,
    LocalDate date,
    LocalTimeRange range,
    String className,
    SubstitutionStatus status,
    ScheduleSide side) {

  public DependentRef {
    Objects.requireNonNull(substitutionId, "substitutionId");
    Objects.requireNonNull(teacherId, "teacherId");
    Objects.requireNonNull(teacherName, "teacherName");
    Objects.requireNonNull(requesterId, "requesterId");
    Objects.requireNonNull(requesterName, "requesterName");
    Objects.requireNonNull(date, "date");
    Objects.requireNonNull(range, "range");
    Objects.requireNonNull(className, "className");
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(side, "side");
  }

  public DependentRef withStatus(SubstitutionStatus next) {
    return new DependentRef(
        substitutionId,
        teacherId,
        teacherName,
        requesterId,
        requesterName,
        substituteId,
        substituteName,
        date,
        range,
        className,
        next,
        side);
  }
}
