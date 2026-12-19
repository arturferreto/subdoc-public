package com.arturferreto.subdoc.substitution.domain;

import com.arturferreto.subdoc.academic.domain.LocalTimeRange;
import com.arturferreto.subdoc.academic.domain.TeachingSchedule;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public final class AvailabilityReleasePolicy {

  private static final Set<LockRole> RECEIVING =
      Set.of(LockRole.SUBSTITUTE, LockRole.SWAP_REQUESTER);

  private AvailabilityReleasePolicy() {}

  public static List<LockEntry> released(ScheduleLock teacherLock, SubstitutionId self) {
    return teacherLock.othersThan(self).stream()
        .filter(entry -> moved(entry) && entry.role() == LockRole.SWAP_ABSENT)
        .toList();
  }

  public static boolean released(
      TeachingSchedule lesson, ScheduleLock teacherLock, SubstitutionId self) {
    return teacherLock.othersThan(self).stream()
        .anyMatch(
            entry ->
                moved(entry)
                    && entry.role() == LockRole.SWAP_ABSENT
                    && entry.timeSlotId().equals(lesson.timeSlotId())
                    && entry.subjectOfferingId().equals(lesson.subjectOfferingId()));
  }

  public static List<LockEntry> received(ScheduleLock teacherLock, SubstitutionId self) {
    return teacherLock.othersThan(self).stream()
        .filter(entry -> moved(entry) && RECEIVING.contains(entry.role()))
        .toList();
  }

  public static Optional<LockEntry> received(
      ScheduleLock teacherLock, SubstitutionId self, LocalTimeRange range) {
    return received(teacherLock, self).stream()
        .filter(entry -> entry.range().contains(range))
        .findFirst();
  }

  public static SubstitutionId reliesOn(LockEntry entry, ScheduleLock teacherLock) {
    if (RECEIVING.contains(entry.role())) {
      return teacherLock.othersThan(entry.substitutionId()).stream()
          .filter(
              other ->
                  moved(other)
                      && other.role() == LockRole.SWAP_ABSENT
                      && other.range().overlaps(entry.range()))
          .map(LockEntry::substitutionId)
          .findFirst()
          .orElse(null);
    }
    if (entry.role() == LockRole.REQUESTER) {
      return received(teacherLock, entry.substitutionId(), entry.range())
          .map(LockEntry::substitutionId)
          .orElse(null);
    }
    return null;
  }

  private static boolean moved(LockEntry entry) {
    return entry.confirmed() && entry.substitutionType() == SubstitutionType.CLASS_SWAP;
  }
}
