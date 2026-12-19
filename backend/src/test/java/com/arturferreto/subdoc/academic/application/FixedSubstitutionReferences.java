package com.arturferreto.subdoc.academic.application;

import com.arturferreto.subdoc.academic.application.port.SubstitutionReferences;
import com.arturferreto.subdoc.academic.domain.RecordKind;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.maintenance.domain.MaintenanceTask;
import com.arturferreto.subdoc.maintenance.domain.Selector;
import java.time.LocalDate;
import java.util.List;

public record FixedSubstitutionReferences(
    long openFutureCount,
    boolean used,
    List<LessonMove> moves,
    List<Asked> asked,
    List<Commitment> commitments)
    implements SubstitutionReferences {

  public static final FixedSubstitutionReferences NONE = new FixedSubstitutionReferences(0, false);

  public FixedSubstitutionReferences(long openFutureCount, boolean used) {
    this(openFutureCount, used, List.of());
  }

  public FixedSubstitutionReferences(long openFutureCount, boolean used, List<LessonMove> moves) {
    this(openFutureCount, used, moves, List.of(), List.of());
  }

  @Override
  public long openFutureSubstitutionsUsing(List<Selector> selectors) {
    return openFutureCount;
  }

  @Override
  public boolean anySubstitutionUses(RecordKind kind, String id) {
    return used;
  }

  @Override
  public long revalidate(MaintenanceTask task) {
    return openFutureCount;
  }

  @Override
  public List<LessonMove> lessonMoves(UserId teacherId, LocalDate from, LocalDate to) {
    return moves;
  }

  @Override
  public List<Asked> asked(UserId teacherId, LocalDate from, LocalDate to) {
    return asked;
  }

  @Override
  public List<Commitment> commitments(UserId teacherId, LocalDate from, LocalDate to) {
    return commitments;
  }
}
