package com.arturferreto.subdoc.academic.application.port;

import com.arturferreto.subdoc.academic.domain.LocalTimeRange;
import com.arturferreto.subdoc.academic.domain.RecordKind;
import com.arturferreto.subdoc.academic.domain.SubjectOfferingId;
import com.arturferreto.subdoc.academic.domain.TimeSlotId;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.maintenance.domain.MaintenanceTask;
import com.arturferreto.subdoc.maintenance.domain.Selector;
import java.time.LocalDate;
import java.util.List;

public interface SubstitutionReferences {

  long openFutureSubstitutionsUsing(List<Selector> selectors);

  boolean anySubstitutionUses(RecordKind kind, String id);

  long revalidate(MaintenanceTask task);

  record LessonMove(
      LocalDate date, SubjectOfferingId offeringId, TimeSlotId timeSlotId, boolean received) {}

  List<LessonMove> lessonMoves(UserId teacherId, LocalDate from, LocalDate to);

  record Asked(LocalDate date, TimeSlotId timeSlotId, String substitutionId) {}

  List<Asked> asked(UserId teacherId, LocalDate from, LocalDate to);

  record Commitment(
      String substitutionId,
      String status,
      String side,
      LocalDate date,
      LocalTimeRange range,
      String subjectName,
      String className,
      String teacherName) {}

  List<Commitment> commitments(UserId teacherId, LocalDate from, LocalDate to);
}
