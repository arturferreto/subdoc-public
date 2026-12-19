package com.arturferreto.subdoc.academic.application;

import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.academic.application.port.AcademicTransaction;
import com.arturferreto.subdoc.academic.application.port.SubstitutionReferences;
import com.arturferreto.subdoc.academic.domain.CalendarEvent;
import com.arturferreto.subdoc.academic.domain.CalendarEventId;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.shared.domain.Patch;
import java.time.Clock;
import java.time.Instant;
import java.util.List;

public class ManageCalendarEvents {

  public record NewCalendarEvent(
      String type, String startDate, String endDate, String description, String followsWeekday) {}

  public record CalendarEventPatch(
      Patch<String> startDate,
      Patch<String> endDate,
      Patch<String> description,
      Patch<String> followsWeekday,
      Patch<Boolean> active) {}

  public record EventChange(CalendarEvent event, long reviewFlaggedCount) {}

  private static final String WHAT = "calendar event";

  private final AcademicStore store;
  private final SubstitutionReferences substitutions;
  private final Clock clock;

  public ManageCalendarEvents(
      AcademicStore store, SubstitutionReferences substitutions, Clock clock) {
    this.store = store;
    this.substitutions = substitutions;
    this.clock = clock;
  }

  public EventChange create(CurrentUser actor, NewCalendarEvent request) {
    CalendarEvent event =
        CalendarEvent.create(
            store.newCalendarEventId(),
            request.type(),
            request.startDate(),
            request.endDate(),
            request.description(),
            request.followsWeekday(),
            actor.id(),
            clock.instant());
    Revalidation revalidation = new Revalidation();
    store.inTransaction(
        tx -> {
          event.requireCompatibleWith(sameDates(tx, event));
          tx.save(event);
          revalidation.request(
              tx, Revalidation.datesChanged(event, event), actor.id(), event.audit().createdAt());
          return event;
        });
    return new EventChange(event, revalidation.run(substitutions));
  }

  public EventChange update(
      CurrentUser actor, CalendarEventId id, long expectedVersion, CalendarEventPatch patch) {
    Instant now = clock.instant();
    Revalidation revalidation = new Revalidation();
    CalendarEvent changed =
        store.inTransaction(
            tx -> {
              CalendarEvent before =
                  Records.require(
                      tx.calendarEvent(id), e -> e.audit().version(), expectedVersion, WHAT);
              CalendarEvent after =
                  before.edit(
                      patch.startDate(),
                      patch.endDate(),
                      patch.description(),
                      patch.followsWeekday(),
                      patch.active(),
                      actor.id(),
                      now);
              if (after.equals(before)) {
                return before;
              }
              after.requireCompatibleWith(sameDates(tx, after));
              tx.save(after);
              revalidation.request(tx, Revalidation.datesChanged(before, after), actor.id(), now);
              return after;
            });
    return new EventChange(changed, revalidation.run(substitutions));
  }

  private static List<CalendarEvent> sameDates(AcademicTransaction tx, CalendarEvent event) {
    return tx.calendarEventsOverlapping(event.startDate(), event.endDate());
  }
}
