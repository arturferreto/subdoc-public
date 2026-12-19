package com.arturferreto.subdoc.academic.application;

import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.academic.application.port.AcademicTransaction;
import com.arturferreto.subdoc.academic.application.port.SubstitutionReferences;
import com.arturferreto.subdoc.academic.domain.GridLock;
import com.arturferreto.subdoc.academic.domain.ScheduleConflict;
import com.arturferreto.subdoc.academic.domain.ScheduleConflict.Side;
import com.arturferreto.subdoc.academic.domain.SubjectOffering;
import com.arturferreto.subdoc.academic.domain.SubjectOfferingId;
import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.academic.domain.TeachingSchedule;
import com.arturferreto.subdoc.academic.domain.TeachingScheduleId;
import com.arturferreto.subdoc.academic.domain.TimeSlot;
import com.arturferreto.subdoc.academic.domain.TimeSlotId;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.shared.domain.Patch;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ManageTeachingSchedules {

  public record NewTeachingSchedule(
      String teacherId,
      String subjectOfferingId,
      String timeSlotId,
      String weekday,
      String validFrom,
      String validUntil) {}

  public record TeachingSchedulePatch(
      Patch<String> validFrom, Patch<String> validUntil, Patch<Boolean> active) {}

  public record LessonChange(TeachingSchedule lesson, long reviewFlaggedCount) {}

  private static final String WHAT = "lesson";
  private static final Logger log = LoggerFactory.getLogger(ManageTeachingSchedules.class);

  private final AcademicStore store;
  private final SubstitutionReferences substitutions;
  private final Clock clock;

  public ManageTeachingSchedules(
      AcademicStore store, SubstitutionReferences substitutions, Clock clock) {
    this.store = store;
    this.substitutions = substitutions;
    this.clock = clock;
  }

  public LessonChange create(CurrentUser actor, NewTeachingSchedule request) {
    UserId teacherId = Records.reference(request.teacherId(), "teacher_id", UserId::parse);
    SubjectOfferingId offeringId =
        Records.reference(
            request.subjectOfferingId(), "subject_offering_id", SubjectOfferingId::parse);
    TimeSlotId timeSlotId =
        Records.reference(request.timeSlotId(), "time_slot_id", TimeSlotId::parse);
    TeachingScheduleId id = store.newTeachingScheduleId();
    Instant now = clock.instant();
    Revalidation revalidation = new Revalidation();
    TeachingSchedule created =
        store.inTransaction(
            tx -> {
              Teacher teacher =
                  tx.teacher(teacherId).orElseThrow(() -> Records.missingReference("teacher_id"));
              SubjectOffering offering =
                  tx.offering(offeringId)
                      .orElseThrow(() -> Records.missingReference("subject_offering_id"));
              TimeSlot timeSlot =
                  tx.timeSlot(timeSlotId)
                      .orElseThrow(() -> Records.missingReference("time_slot_id"));
              TeachingSchedule lesson =
                  TeachingSchedule.create(
                      id,
                      teacher,
                      offering,
                      timeSlot,
                      request.weekday(),
                      request.validFrom(),
                      request.validUntil(),
                      actor.id(),
                      now);
              Locks locks = Locks.of(tx, lesson);
              Set<TeachingScheduleId> stale = requireNoConflicts(tx, lesson, locks);
              tx.save(lesson);
              locks.add(tx, lesson, stale);
              tx.saveLessonCount(teacher.withLessons(1));
              if (!timeSlot.inTimetable()) {
                tx.save(timeSlot.markedInTimetable());
              }
              revalidation.request(tx, Revalidation.lessonChanged(lesson), actor.id(), now);
              return lesson;
            });
    return new LessonChange(created, revalidation.run(substitutions));
  }

  public LessonChange update(
      CurrentUser actor, TeachingScheduleId id, long expectedVersion, TeachingSchedulePatch patch) {
    Instant now = clock.instant();
    Revalidation revalidation = new Revalidation();
    TeachingSchedule changed =
        store.inTransaction(
            tx -> {
              TeachingSchedule before =
                  Records.require(
                      tx.teachingSchedule(id), l -> l.audit().version(), expectedVersion, WHAT);
              TeachingSchedule after =
                  before.edit(
                      patch.validFrom(), patch.validUntil(), patch.active(), actor.id(), now);
              if (after.equals(before)) {
                return before;
              }
              boolean activates = after.active() && !before.active();
              boolean deactivates = !after.active() && before.active();
              Optional<Teacher> teacher =
                  activates || deactivates ? tx.teacher(before.teacherId()) : Optional.empty();
              if (activates) {
                TeachingSchedule.requireActiveReferences(
                    teacher.orElseThrow(),
                    tx.offering(before.subjectOfferingId()).orElseThrow(),
                    tx.timeSlot(before.timeSlotId()).orElseThrow());
              }
              Locks locks = after.active() || deactivates ? Locks.of(tx, after) : null;
              Set<TeachingScheduleId> stale =
                  after.active() ? requireNoConflicts(tx, after, locks) : Set.of();
              tx.save(after);
              if (after.active()) {
                locks.add(tx, after, stale);
              } else if (deactivates) {
                locks.remove(tx, after);
              }
              if (activates || deactivates) {
                teacher.ifPresent(t -> tx.saveLessonCount(countedLessons(t, activates ? 1 : -1)));
              }
              revalidation.request(tx, Revalidation.lessonChanged(after), actor.id(), now);
              return after;
            });
    return new LessonChange(changed, revalidation.run(substitutions));
  }

  private static Teacher countedLessons(Teacher teacher, int delta) {
    if (delta < 0 && teacher.activeScheduleCount() == 0) {
      log.warn("The lesson counter of teacher {} was already 0", teacher.id());
    }
    return teacher.withLessons(delta);
  }

  private static Set<TeachingScheduleId> requireNoConflicts(
      AcademicTransaction tx, TeachingSchedule lesson, Locks locks) {
    GridLock.Entry entry = lesson.lockEntry();
    Map<UserId, Optional<Teacher>> teachers = new HashMap<>();
    Function<UserId, Optional<Teacher>> teacherOf =
        teacherId -> teachers.computeIfAbsent(teacherId, tx::teacher);
    List<GridLock.Entry> sameTeacher = locks.teacher().overlapping(entry);
    List<GridLock.Entry> sameClass =
        locks.schoolClass().overlapping(entry).stream()
            .filter(other -> !other.teacherId().equals(lesson.teacherId()))
            .filter(other -> teacherOf.apply(other.teacherId()).map(Teacher::active).orElse(false))
            .toList();
    if (sameTeacher.isEmpty() && sameClass.isEmpty()) {
      return Set.of();
    }
    List<TeachingScheduleId> ids = new ArrayList<>();
    sameTeacher.forEach(e -> ids.add(e.teachingScheduleId()));
    sameClass.forEach(e -> ids.add(e.teachingScheduleId()));
    Map<TeachingScheduleId, TeachingSchedule> blocking =
        tx.teachingSchedules(ids).stream()
            .collect(Collectors.toMap(TeachingSchedule::id, Function.identity()));
    List<ScheduleConflict> conflicts = new ArrayList<>();
    for (GridLock.Entry other : sameTeacher) {
      conflict(tx, Side.TEACHER, blocking.get(other.teachingScheduleId()), teacherOf)
          .ifPresent(conflicts::add);
    }
    for (GridLock.Entry other : sameClass) {
      conflict(tx, Side.CLASS, blocking.get(other.teachingScheduleId()), teacherOf)
          .ifPresent(conflicts::add);
    }
    if (!conflicts.isEmpty()) {
      throw new TeachingScheduleConflictException(conflicts);
    }
    Set<TeachingScheduleId> stale = new HashSet<>(ids);
    stale.removeAll(blocking.keySet());
    return stale;
  }

  private static Optional<ScheduleConflict> conflict(
      AcademicTransaction tx,
      Side side,
      TeachingSchedule other,
      Function<UserId, Optional<Teacher>> teacherOf) {
    if (other == null) {
      return Optional.empty();
    }
    Optional<SubjectOffering> offering = tx.offering(other.subjectOfferingId());
    return Optional.of(
        new ScheduleConflict(
            side,
            other.id(),
            other.teacherId(),
            teacherOf.apply(other.teacherId()).map(Teacher::name).orElse(null),
            other.classId(),
            offering.map(SubjectOffering::className).orElse(null),
            offering.map(SubjectOffering::subjectName).orElse(null),
            other.weekday(),
            tx.timeSlot(other.timeSlotId()).map(TimeSlot::name).orElse(null),
            other.range(),
            other.validFrom(),
            other.validUntil()));
  }

  private record Locks(GridLock teacher, GridLock schoolClass) {

    static Locks of(AcademicTransaction tx, TeachingSchedule lesson) {
      return new Locks(
          tx.gridLock(GridLock.teacherLockId(lesson.teacherId(), lesson.weekday())),
          tx.gridLock(GridLock.classLockId(lesson.classId(), lesson.weekday())));
    }

    void add(AcademicTransaction tx, TeachingSchedule lesson, Set<TeachingScheduleId> stale) {
      tx.save(pruned(teacher, stale).with(lesson.lockEntry()));
      tx.save(pruned(schoolClass, stale).with(lesson.lockEntry()));
    }

    private static GridLock pruned(GridLock lock, Set<TeachingScheduleId> stale) {
      GridLock result = lock;
      for (TeachingScheduleId id : stale) {
        result = result.without(id);
      }
      return result;
    }

    void remove(AcademicTransaction tx, TeachingSchedule lesson) {
      tx.save(teacher.without(lesson.id()));
      tx.save(schoolClass.without(lesson.id()));
    }
  }
}
