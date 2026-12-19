package com.arturferreto.subdoc.substitution.domain;

import com.arturferreto.subdoc.academic.domain.ClassId;
import com.arturferreto.subdoc.academic.domain.CourseId;
import com.arturferreto.subdoc.academic.domain.LocalTimeRange;
import com.arturferreto.subdoc.academic.domain.SubjectId;
import com.arturferreto.subdoc.identity.domain.UserId;
import java.time.LocalDate;
import java.util.List;
import java.util.Objects;

public record SubstitutionSummary(
    SubstitutionId id,
    Person requester,
    Person substitute,
    LocalDate date,
    LocalTimeRange range,
    List<TimeSlotSnapshot> timeSlots,
    SubstitutionStatus status,
    SubstitutionType type,
    LocalDate swapDate,
    LocalTimeRange swapRange,
    boolean reviewRequired,
    long version,
    List<UserId> participantIds,
    CourseId courseId,
    ClassId classId,
    SubjectId subjectId,
    LeaveRef leave) {

  public SubstitutionSummary {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(requester, "requester");
    Objects.requireNonNull(date, "date");
    Objects.requireNonNull(range, "range");
    Objects.requireNonNull(status, "status");
    Objects.requireNonNull(type, "type");
    timeSlots = List.copyOf(timeSlots);
    participantIds = List.copyOf(participantIds);
  }

  public static SubstitutionSummary of(Substitution s) {
    ClassSwap swap = s.classSwap();
    return new SubstitutionSummary(
        s.id(),
        s.requester(),
        s.substitute(),
        s.date(),
        s.range(),
        s.timeSlots(),
        s.status(),
        s.type(),
        swap == null ? null : swap.date(),
        swap == null ? null : swap.range(),
        s.review() != null,
        s.version(),
        s.participantIds(),
        s.lesson().courseId(),
        s.lesson().classId(),
        s.lesson().subjectId(),
        s.leave());
  }
}
