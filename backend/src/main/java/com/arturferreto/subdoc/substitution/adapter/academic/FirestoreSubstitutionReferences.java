package com.arturferreto.subdoc.substitution.adapter.academic;

import static com.arturferreto.subdoc.platform.firebase.FirestoreCalls.await;

import com.arturferreto.subdoc.academic.application.port.SubstitutionReferences;
import com.arturferreto.subdoc.academic.domain.RecordKind;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.maintenance.domain.MaintenanceTask;
import com.arturferreto.subdoc.maintenance.domain.Selector;
import com.arturferreto.subdoc.substitution.application.ReviewSubstitutions;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore;
import com.arturferreto.subdoc.substitution.domain.AvailabilityReleasePolicy;
import com.arturferreto.subdoc.substitution.domain.ClassSwap;
import com.arturferreto.subdoc.substitution.domain.LockRole;
import com.arturferreto.subdoc.substitution.domain.ScheduleLock;
import com.arturferreto.subdoc.substitution.domain.ScheduleSide;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import com.google.cloud.firestore.Firestore;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

@Component
class FirestoreSubstitutionReferences implements SubstitutionReferences {

  private static final Set<SubstitutionStatus> COMMITTED =
      EnumSet.of(SubstitutionStatus.WAITING_CONFIRMATION, SubstitutionStatus.CONFIRMED);

  private final Firestore firestore;
  private final ReviewSubstitutions review;
  private final SubstitutionStore store;

  FirestoreSubstitutionReferences(
      Firestore firestore, ReviewSubstitutions review, SubstitutionStore store) {
    this.firestore = firestore;
    this.review = review;
    this.store = store;
  }

  @Override
  public long openFutureSubstitutionsUsing(List<Selector> selectors) {
    return review.count(selectors);
  }

  @Override
  public boolean anySubstitutionUses(RecordKind kind, String id) {
    return kind == RecordKind.TIME_SLOT
        && !await(
                firestore
                    .collection("substitutions")
                    .whereArrayContains("time_slot_ids", id)
                    .limit(1)
                    .get())
            .isEmpty();
  }

  @Override
  public long revalidate(MaintenanceTask task) {
    return review.process(task);
  }

  @Override
  public List<Asked> asked(UserId teacherId, LocalDate from, LocalDate to) {
    List<Asked> asked = new ArrayList<>();
    for (ScheduleLock lock : teacherLocks(teacherId, from, to)) {
      lock.entries().stream()
          .filter(entry -> entry.role() == LockRole.REQUESTER)
          .forEach(
              entry ->
                  asked.add(
                      new Asked(lock.date(), entry.timeSlotId(), entry.substitutionId().value())));
    }
    return asked;
  }

  @Override
  public List<Commitment> commitments(UserId teacherId, LocalDate from, LocalDate to) {
    Set<SubstitutionId> ids = new LinkedHashSet<>();
    for (ScheduleLock lock : teacherLocks(teacherId, from, to)) {
      lock.entries().stream()
          .filter(e -> e.role() == LockRole.SUBSTITUTE || e.role() == LockRole.SWAP_REQUESTER)
          .forEach(e -> ids.add(e.substitutionId()));
    }
    List<Commitment> commitments = new ArrayList<>();
    for (Substitution s : store.findWithoutJustification(ids)) {
      if (!COMMITTED.contains(s.status())) {
        continue;
      }
      SubstitutionId id = s.id();
      if (s.substitute() != null
          && s.substitute().id().equals(teacherId)
          && within(s.date(), from, to)) {
        commitments.add(
            new Commitment(
                id.value(),
                s.status().name(),
                ScheduleSide.MAIN.name(),
                s.date(),
                s.range(),
                s.lesson().subjectName(),
                s.lesson().className(),
                s.requester().name()));
      }
      ClassSwap swap = s.classSwap();
      if (swap != null && s.requester().id().equals(teacherId) && within(swap.date(), from, to)) {
        commitments.add(
            new Commitment(
                id.value(),
                s.status().name(),
                ScheduleSide.SWAP.name(),
                swap.date(),
                swap.range(),
                swap.lesson().subjectName(),
                swap.lesson().className(),
                swap.teacher().name()));
      }
    }
    commitments.sort(Comparator.comparing(Commitment::date).thenComparing(c -> c.range().start()));
    return commitments;
  }

  private static boolean within(LocalDate date, LocalDate from, LocalDate to) {
    return !date.isBefore(from) && !date.isAfter(to);
  }

  private List<ScheduleLock> teacherLocks(UserId teacherId, LocalDate from, LocalDate to) {
    return store.findLocks(
        from.datesUntil(to.plusDays(1))
            .map(date -> ScheduleLock.forTeacher(teacherId, date))
            .toList());
  }

  @Override
  public List<LessonMove> lessonMoves(UserId teacherId, LocalDate from, LocalDate to) {
    List<LessonMove> moves = new ArrayList<>();
    for (ScheduleLock lock : teacherLocks(teacherId, from, to)) {
      AvailabilityReleasePolicy.released(lock, null)
          .forEach(
              entry ->
                  moves.add(
                      new LessonMove(
                          lock.date(), entry.subjectOfferingId(), entry.timeSlotId(), false)));
      AvailabilityReleasePolicy.received(lock, null)
          .forEach(
              entry ->
                  moves.add(
                      new LessonMove(
                          lock.date(), entry.subjectOfferingId(), entry.timeSlotId(), true)));
    }
    return moves;
  }
}
