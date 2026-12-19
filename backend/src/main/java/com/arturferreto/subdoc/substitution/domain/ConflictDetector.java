package com.arturferreto.subdoc.substitution.domain;

import com.arturferreto.subdoc.academic.domain.TeachingSchedule;
import com.arturferreto.subdoc.academic.domain.TimeSlotId;
import com.arturferreto.subdoc.identity.domain.UserId;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ConflictDetector {

  private static final Set<LockRole> REQUESTER_BUSY =
      Set.of(LockRole.SUBSTITUTE, LockRole.SWAP_REQUESTER, LockRole.REQUESTER);

  public List<Conflict> requesterAndClass(
      Substitution proposed, ScheduleLock requesterLock, ScheduleLock classLock) {
    return requesterAndClass(
        proposed,
        ScheduleSide.MAIN,
        proposed.date(),
        proposed.timeSlots(),
        requesterLock,
        classLock);
  }

  public List<Conflict> swapSide(
      Substitution proposed,
      ScheduleLock requesterLock,
      ScheduleLock classLock,
      List<TeachingSchedule> requesterLessons) {
    ClassSwap swap = proposed.classSwap();
    List<Conflict> all =
        new ArrayList<>(
            requesterAndClass(
                proposed,
                ScheduleSide.SWAP,
                swap.date(),
                swap.timeSlots(),
                requesterLock,
                classLock));
    for (TimeSlotSnapshot slot : swap.timeSlots()) {
      for (TeachingSchedule lesson : requesterLessons) {
        if (lesson.range().overlaps(slot.range())
            && !AvailabilityReleasePolicy.released(lesson, requesterLock, proposed.id())) {
          all.add(
              new Conflict(
                  ConflictCode.SUBSTITUTE_REGULAR_CLASS_CONFLICT,
                  ScheduleSide.SWAP,
                  swap.date(),
                  slot.timeSlotId(),
                  slot.name(),
                  lesson.range(),
                  proposed.requester().id(),
                  lesson.classId(),
                  null,
                  lesson.subjectOfferingId()));
        }
      }
    }
    return all;
  }

  private List<Conflict> requesterAndClass(
      Substitution proposed,
      ScheduleSide side,
      LocalDate date,
      List<TimeSlotSnapshot> slots,
      ScheduleLock requesterLock,
      ScheduleLock classLock) {
    List<Conflict> duplicates = new ArrayList<>();
    List<Conflict> classConflicts = new ArrayList<>();
    List<Conflict> requesterConflicts = new ArrayList<>();
    Map<TimeSlotId, SubstitutionId> givers =
        side == ScheduleSide.MAIN ? givers(proposed, slots, requesterLock) : Map.of();
    for (TimeSlotSnapshot slot : slots) {
      Set<SubstitutionId> reported = new HashSet<>();
      SubstitutionId giver = givers.get(slot.timeSlotId());
      if (giver != null) {
        reported.add(giver);
      }
      for (LockEntry entry : classLock.othersThan(proposed.id())) {
        if (!entry.range().overlaps(slot.range()) || entry.substitutionId().equals(giver)) {
          continue;
        }
        reported.add(entry.substitutionId());
        boolean sameRequester = entry.requesterId().equals(proposed.requester().id());
        (sameRequester ? duplicates : classConflicts)
            .add(
                conflict(
                    sameRequester
                        ? ConflictCode.DUPLICATE_SUBSTITUTION
                        : ConflictCode.CLASS_SCHEDULE_CONFLICT,
                    proposed,
                    side,
                    date,
                    slot,
                    entry));
      }
      for (LockEntry entry : requesterLock.othersThan(proposed.id())) {
        if (REQUESTER_BUSY.contains(entry.role())
            && entry.range().overlaps(slot.range())
            && reported.add(entry.substitutionId())) {
          requesterConflicts.add(
              conflict(
                  ConflictCode.REQUESTER_SCHEDULE_CONFLICT, proposed, side, date, slot, entry));
        }
      }
    }
    List<Conflict> all = new ArrayList<>(duplicates);
    all.addAll(classConflicts);
    all.addAll(requesterConflicts);
    return all;
  }

  private static Map<TimeSlotId, SubstitutionId> givers(
      Substitution proposed, List<TimeSlotSnapshot> slots, ScheduleLock requesterLock) {
    Map<TimeSlotId, SubstitutionId> givers = new HashMap<>();
    for (TimeSlotSnapshot slot : slots) {
      LockEntry received =
          AvailabilityReleasePolicy.received(requesterLock, proposed.id(), slot.range())
              .orElse(null);
      if (received == null) {
        return Map.of();
      }
      givers.put(slot.timeSlotId(), received.substitutionId());
    }
    return givers;
  }

  public List<Conflict> substitute(
      Substitution proposed,
      UserId substituteId,
      ScheduleLock substituteLock,
      List<TeachingSchedule> substituteLessons) {
    if (substituteId.equals(proposed.requester().id())) {
      TimeSlotSnapshot first = proposed.timeSlots().getFirst();
      return List.of(
          new Conflict(
              ConflictCode.REQUESTER_IS_SUBSTITUTE,
              ScheduleSide.MAIN,
              proposed.date(),
              first.timeSlotId(),
              first.name(),
              proposed.range(),
              substituteId,
              proposed.lesson().classId(),
              null,
              null));
    }
    List<Conflict> busy = new ArrayList<>();
    List<Conflict> teaching = new ArrayList<>();
    for (TimeSlotSnapshot slot : proposed.timeSlots()) {
      for (LockEntry entry : substituteLock.othersThan(proposed.id())) {
        if (REQUESTER_BUSY.contains(entry.role()) && entry.range().overlaps(slot.range())) {
          busy.add(
              new Conflict(
                  ConflictCode.SUBSTITUTE_SCHEDULE_CONFLICT,
                  ScheduleSide.MAIN,
                  proposed.date(),
                  slot.timeSlotId(),
                  slot.name(),
                  entry.range(),
                  substituteId,
                  entry.classId(),
                  entry.substitutionId(),
                  null));
        }
      }
      for (TeachingSchedule lesson : substituteLessons) {
        if (lesson.range().overlaps(slot.range())
            && !AvailabilityReleasePolicy.released(lesson, substituteLock, proposed.id())) {
          teaching.add(
              new Conflict(
                  ConflictCode.SUBSTITUTE_REGULAR_CLASS_CONFLICT,
                  ScheduleSide.MAIN,
                  proposed.date(),
                  slot.timeSlotId(),
                  slot.name(),
                  lesson.range(),
                  substituteId,
                  lesson.classId(),
                  null,
                  lesson.subjectOfferingId()));
        }
      }
    }
    List<Conflict> all = new ArrayList<>(busy);
    all.addAll(teaching);
    return all;
  }

  private static Conflict conflict(
      ConflictCode code,
      Substitution proposed,
      ScheduleSide side,
      LocalDate date,
      TimeSlotSnapshot slot,
      LockEntry entry) {
    return new Conflict(
        code,
        side,
        date,
        slot.timeSlotId(),
        slot.name(),
        entry.range(),
        code == ConflictCode.CLASS_SCHEDULE_CONFLICT
            ? entry.teacherId()
            : proposed.requester().id(),
        entry.classId(),
        entry.substitutionId(),
        null);
  }
}
