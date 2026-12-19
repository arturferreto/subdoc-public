package com.arturferreto.subdoc.importing.application;

import com.arturferreto.subdoc.academic.application.ManageTimeSlots;
import com.arturferreto.subdoc.academic.application.ManageTimeSlots.NewTimeSlot;
import com.arturferreto.subdoc.academic.application.ManageTimeSlots.TimeSlotPatch;
import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.academic.domain.TimeSlot;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.importing.domain.ImportType;
import com.arturferreto.subdoc.shared.domain.Patch;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class TimeSlotsImporter implements Importer {

  private final AcademicStore store;
  private final ManageTimeSlots timeSlots;
  private final Clock clock;

  public TimeSlotsImporter(AcademicStore store, ManageTimeSlots timeSlots, Clock clock) {
    this.store = store;
    this.timeSlots = timeSlots;
    this.clock = clock;
  }

  @Override
  public ImportType type() {
    return ImportType.TIME_SLOTS;
  }

  @Override
  public List<String> columns() {
    return List.of("name", "shift", "start_time", "end_time", "order");
  }

  @Override
  public List<String> example() {
    return List.of("1º período", "MORNING", "07:30", "08:20", "1");
  }

  @Override
  public List<RowPlan> plan(CurrentUser actor, List<Map<String, String>> lines) {
    Instant now = clock.instant();
    Map<String, TimeSlot> byKey = new HashMap<>();
    store.findAllTimeSlots().forEach(slot -> byKey.put(slot.uniqueKey().value(), slot));
    Set<String> seen = new HashSet<>();
    List<RowPlan> plans = new ArrayList<>();
    for (Map<String, String> line : lines) {
      String name = line.get("name");
      plans.add(
          RowPlan.check(
              "start_time",
              () -> {
                Integer order = Importer.integer(line, "order");
                NewTimeSlot request =
                    new NewTimeSlot(
                        name,
                        line.get("shift"),
                        line.get("start_time"),
                        line.get("end_time"),
                        order);
                TimeSlot slot =
                    TimeSlot.create(
                        store.newTimeSlotId(),
                        name,
                        request.shift(),
                        request.startTime(),
                        request.endTime(),
                        order,
                        actor.id(),
                        now);
                String key = slot.uniqueKey().value();
                if (!seen.add(key)) {
                  return RowPlan.duplicate("start_time");
                }
                TimeSlot existing = byKey.get(key);
                if (existing == null) {
                  return RowPlan.create(key, () -> timeSlots.create(actor, request));
                }
                Patch<String> newName = Patch.of(name);
                Patch<Integer> newOrder = Patch.of(order);
                TimeSlot edited =
                    existing.edit(
                        newName,
                        Patch.absent(),
                        Patch.absent(),
                        Patch.absent(),
                        newOrder,
                        Patch.absent(),
                        actor.id(),
                        now);
                if (edited.equals(existing)) {
                  return RowPlan.skip(key);
                }
                TimeSlotPatch patch =
                    new TimeSlotPatch(
                        newName,
                        Patch.absent(),
                        Patch.absent(),
                        Patch.absent(),
                        newOrder,
                        Patch.absent());
                return RowPlan.update(
                    key,
                    () ->
                        timeSlots.update(actor, existing.id(), existing.audit().version(), patch));
              }));
    }
    return plans;
  }
}
