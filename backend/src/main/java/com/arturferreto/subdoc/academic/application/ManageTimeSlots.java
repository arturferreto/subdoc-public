package com.arturferreto.subdoc.academic.application;

import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.academic.application.port.SubstitutionReferences;
import com.arturferreto.subdoc.academic.domain.RecordKind;
import com.arturferreto.subdoc.academic.domain.TimeSlot;
import com.arturferreto.subdoc.academic.domain.TimeSlotId;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.maintenance.domain.Selector;
import com.arturferreto.subdoc.shared.domain.Patch;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

public class ManageTimeSlots {

  public record NewTimeSlot(
      String name, String shift, String startTime, String endTime, Integer order) {}

  public record TimeSlotPatch(
      Patch<String> name,
      Patch<String> shift,
      Patch<String> startTime,
      Patch<String> endTime,
      Patch<Integer> order,
      Patch<Boolean> active) {}

  public record TimeSlotEdit(TimeSlot timeSlot, boolean newVersion) {}

  private static final String WHAT = "time slot";

  private final AcademicStore store;
  private final SubstitutionReferences substitutions;
  private final Clock clock;

  public ManageTimeSlots(AcademicStore store, SubstitutionReferences substitutions, Clock clock) {
    this.store = store;
    this.substitutions = substitutions;
    this.clock = clock;
  }

  public TimeSlot create(CurrentUser actor, NewTimeSlot request) {
    TimeSlot timeSlot =
        TimeSlot.create(
            store.newTimeSlotId(),
            request.name(),
            request.shift(),
            request.startTime(),
            request.endTime(),
            request.order(),
            actor.id(),
            clock.instant());
    return store.inTransaction(
        tx -> {
          Records.requireFree(tx, timeSlot.uniqueKey(), WHAT);
          tx.save(timeSlot);
          tx.createUniqueKey(timeSlot.uniqueKey(), timeSlot.id().value());
          return timeSlot;
        });
  }

  public TimeSlotEdit update(
      CurrentUser actor, TimeSlotId id, long expectedVersion, TimeSlotPatch patch) {
    Instant now = clock.instant();
    boolean usedBySubstitution =
        substitutions.anySubstitutionUses(RecordKind.TIME_SLOT, id.value());
    TimeSlotId newVersionId = store.newTimeSlotId();
    Revalidation revalidation = new Revalidation();
    List<Selector> usingIt = Revalidation.using(RecordKind.TIME_SLOT, id.value());
    TimeSlotEdit edit =
        store.inTransaction(
            tx -> {
              TimeSlot before =
                  Records.require(tx.timeSlot(id), t -> t.audit().version(), expectedVersion, WHAT);
              TimeSlot after =
                  before.edit(
                      patch.name(),
                      patch.shift(),
                      patch.startTime(),
                      patch.endTime(),
                      patch.order(),
                      patch.active(),
                      actor.id(),
                      now);
              if (after.equals(before)) {
                return new TimeSlotEdit(before, false);
              }
              boolean newTimes = !after.range().equals(before.range());
              if (newTimes && (usedBySubstitution || before.inTimetable())) {
                TimeSlot version = after.newVersion(newVersionId, actor.id(), now);
                Records.requireFree(tx, version.uniqueKey(), WHAT);
                tx.save(before.deactivate(actor.id(), now));
                tx.save(version);
                tx.createUniqueKey(version.uniqueKey(), version.id().value());
                revalidation.request(tx, usingIt, actor.id(), now);
                return new TimeSlotEdit(version, true);
              }
              Records.KeyChange keyChange =
                  Records.keyChange(tx, before.uniqueKey(), after.uniqueKey(), id.value(), WHAT);
              tx.save(after);
              Records.apply(tx, keyChange, before.uniqueKey(), after.uniqueKey(), id.value());
              if (after.active() != before.active()) {
                revalidation.request(tx, usingIt, actor.id(), now);
              }
              return new TimeSlotEdit(after, false);
            });
    revalidation.run(substitutions);
    return edit;
  }
}
