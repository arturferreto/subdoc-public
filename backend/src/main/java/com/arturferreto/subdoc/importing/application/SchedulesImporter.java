package com.arturferreto.subdoc.importing.application;

import com.arturferreto.subdoc.academic.application.ManageTeachingSchedules;
import com.arturferreto.subdoc.academic.application.ManageTeachingSchedules.NewTeachingSchedule;
import com.arturferreto.subdoc.academic.application.ManageTeachingSchedules.TeachingSchedulePatch;
import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.academic.domain.GridLock;
import com.arturferreto.subdoc.academic.domain.SubjectOffering;
import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.academic.domain.TeachingSchedule;
import com.arturferreto.subdoc.academic.domain.TimeSlot;
import com.arturferreto.subdoc.identity.application.port.IdentityStore;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.importing.domain.ImportType;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.Patch;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class SchedulesImporter implements Importer {

  private final AcademicStore store;
  private final IdentityStore identity;
  private final ManageTeachingSchedules schedules;
  private final Clock clock;

  public SchedulesImporter(
      AcademicStore store, IdentityStore identity, ManageTeachingSchedules schedules, Clock clock) {
    this.store = store;
    this.identity = identity;
    this.schedules = schedules;
    this.clock = clock;
  }

  @Override
  public ImportType type() {
    return ImportType.TEACHING_SCHEDULES;
  }

  @Override
  public List<String> columns() {
    return List.of(
        "teacher_email",
        "course_acronym",
        "class_name",
        "class_year",
        "subject_name",
        "weekday",
        "shift",
        "start_time",
        "end_time",
        "valid_from",
        "valid_until");
  }

  @Override
  public List<String> example() {
    return List.of(
        "maria.souza@escola.example",
        "TI",
        "1º Ano",
        "2027",
        "Matemática",
        "MONDAY",
        "MORNING",
        "07:30",
        "08:20",
        "2027-02-22",
        "");
  }

  @Override
  public List<RowPlan> plan(CurrentUser actor, List<Map<String, String>> lines) {
    Instant now = clock.instant();
    References references = new References(store, identity);
    Map<String, TeachingSchedule> byKey = new HashMap<>();
    Map<String, GridLock> locks = new HashMap<>();
    for (TeachingSchedule lesson : store.findAllLessons()) {
      byKey.put(key(lesson), lesson);
      if (lesson.active()) {
        hold(locks, lesson);
      }
    }
    Set<String> seen = new HashSet<>();
    List<RowPlan> plans = new ArrayList<>();
    for (Map<String, String> line : lines) {
      plans.add(
          RowPlan.check(
              "weekday",
              () -> {
                Teacher teacher = references.teacher(line);
                SubjectOffering offering = references.offering(line);
                TimeSlot slot = references.timeSlot(line);
                TeachingSchedule existing =
                    byKey.get(
                        String.join(
                            "|",
                            teacher.id().value(),
                            offering.id().value(),
                            slot.id().value(),
                            TeachingSchedule.startOf(line.get("weekday"), line.get("valid_from"))));
                Patch<String> validUntil = Patch.of(line.get("valid_until"));
                TeachingSchedule lesson;
                if (existing == null) {
                  References.requireActive("teacher_email", teacher.active());
                  References.requireActive("subject_name", offering.active());
                  References.requireActive("start_time", slot.active());
                  lesson =
                      TeachingSchedule.create(
                          store.newTeachingScheduleId(),
                          teacher,
                          offering,
                          slot,
                          line.get("weekday"),
                          line.get("valid_from"),
                          line.get("valid_until"),
                          actor.id(),
                          now);
                } else {
                  lesson =
                      existing.edit(Patch.absent(), validUntil, Patch.absent(), actor.id(), now);
                }
                String key = key(lesson);
                if (!seen.add(key)) {
                  return RowPlan.duplicate("weekday");
                }
                if (lesson.equals(existing)) {
                  return RowPlan.skip(key);
                }
                if (lesson.active()) {
                  requireNoOverlap(lesson, locks, references);
                  hold(locks, lesson);
                }
                if (existing == null) {
                  NewTeachingSchedule request =
                      new NewTeachingSchedule(
                          teacher.id().value(),
                          offering.id().value(),
                          slot.id().value(),
                          line.get("weekday"),
                          line.get("valid_from"),
                          line.get("valid_until"));
                  return RowPlan.create(key, () -> schedules.create(actor, request));
                }
                TeachingSchedulePatch patch =
                    new TeachingSchedulePatch(Patch.absent(), validUntil, Patch.absent());
                return RowPlan.update(
                    key,
                    () ->
                        schedules.update(actor, existing.id(), existing.audit().version(), patch));
              }));
    }
    return plans;
  }

  private static void requireNoOverlap(
      TeachingSchedule lesson, Map<String, GridLock> locks, References references) {
    GridLock.Entry entry = lesson.lockEntry();
    boolean teacherBusy =
        !lock(locks, GridLock.teacherLockId(lesson.teacherId(), lesson.weekday()))
            .overlapping(entry)
            .isEmpty();
    boolean classBusy =
        lock(locks, GridLock.classLockId(lesson.classId(), lesson.weekday()))
            .overlapping(entry)
            .stream()
            .filter(other -> !other.teacherId().equals(lesson.teacherId()))
            .map(other -> references.teacher(other.teacherId()))
            .anyMatch(other -> other != null && other.active());
    if (teacherBusy || classBusy) {
      throw new DomainException(
          ProblemCode.TEACHING_SCHEDULE_CONFLICT, "The lesson overlaps another one (M-11)");
    }
  }

  private static void hold(Map<String, GridLock> locks, TeachingSchedule lesson) {
    for (String id :
        List.of(
            GridLock.teacherLockId(lesson.teacherId(), lesson.weekday()),
            GridLock.classLockId(lesson.classId(), lesson.weekday()))) {
      locks.put(id, lock(locks, id).with(lesson.lockEntry()));
    }
  }

  private static GridLock lock(Map<String, GridLock> locks, String id) {
    return locks.getOrDefault(id, GridLock.empty(id));
  }

  private static String key(TeachingSchedule lesson) {
    return String.join(
        "|",
        lesson.teacherId().value(),
        lesson.subjectOfferingId().value(),
        lesson.timeSlotId().value(),
        lesson.start());
  }
}
