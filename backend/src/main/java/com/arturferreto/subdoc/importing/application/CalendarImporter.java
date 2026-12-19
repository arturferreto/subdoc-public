package com.arturferreto.subdoc.importing.application;

import com.arturferreto.subdoc.academic.application.ManageAcademicTerms;
import com.arturferreto.subdoc.academic.application.ManageAcademicTerms.AcademicTermPatch;
import com.arturferreto.subdoc.academic.application.ManageAcademicTerms.NewAcademicTerm;
import com.arturferreto.subdoc.academic.application.ManageCalendarEvents;
import com.arturferreto.subdoc.academic.application.ManageCalendarEvents.CalendarEventPatch;
import com.arturferreto.subdoc.academic.application.ManageCalendarEvents.NewCalendarEvent;
import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.academic.domain.AcademicTerm;
import com.arturferreto.subdoc.academic.domain.AcademicTermId;
import com.arturferreto.subdoc.academic.domain.CalendarEvent;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.importing.domain.ImportRow.CellError;
import com.arturferreto.subdoc.importing.domain.ImportType;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.Patch;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class CalendarImporter implements Importer {

  private static final String TERM = "TERM";

  private final AcademicStore store;
  private final ManageAcademicTerms terms;
  private final ManageCalendarEvents events;
  private final Clock clock;

  public CalendarImporter(
      AcademicStore store, ManageAcademicTerms terms, ManageCalendarEvents events, Clock clock) {
    this.store = store;
    this.terms = terms;
    this.events = events;
    this.clock = clock;
  }

  @Override
  public ImportType type() {
    return ImportType.ACADEMIC_CALENDAR;
  }

  @Override
  public List<String> columns() {
    return List.of(
        "record_type",
        "year",
        "semester",
        "start_date",
        "end_date",
        "description",
        "follows_weekday");
  }

  @Override
  public List<String> example() {
    return List.of(TERM, "2027", "1", "2027-02-22", "2027-07-09", "", "");
  }

  @Override
  public List<RowPlan> plan(CurrentUser actor, List<Map<String, String>> lines) {
    Instant now = clock.instant();
    Map<AcademicTermId, AcademicTerm> termsById = new HashMap<>();
    store.findAcademicTerms().forEach(term -> termsById.put(term.id(), term));
    Map<String, CalendarEvent> eventsByKey = new HashMap<>();
    store.findCalendarEvents().forEach(event -> eventsByKey.put(key(event), event));
    Set<String> seen = new HashSet<>();
    List<RowPlan> plans = new ArrayList<>();
    for (Map<String, String> line : lines) {
      RowPlan plan =
          RowPlan.check(
              "start_date",
              () -> {
                String recordType = line.get("record_type");
                if (recordType == null) {
                  throw DomainException.invalid(
                      "record_type", FieldErrorCode.REQUIRED, "The record type is required");
                }
                return TERM.equals(recordType)
                    ? term(actor, line, termsById, seen, now)
                    : event(actor, line, eventsByKey, seen, now);
              });
      plans.add(recordTypeColumn(plan));
    }
    return plans;
  }

  private RowPlan term(
      CurrentUser actor,
      Map<String, String> line,
      Map<AcademicTermId, AcademicTerm> termsById,
      Set<String> seen,
      Instant now) {
    NewAcademicTerm request =
        new NewAcademicTerm(
            Importer.integer(line, "year"),
            Importer.integer(line, "semester"),
            line.get("start_date"),
            line.get("end_date"));
    AcademicTerm term =
        AcademicTerm.create(
            request.year(),
            request.semester(),
            request.startDate(),
            request.endDate(),
            actor.id(),
            now);
    String key = TERM + "|" + term.id().value();
    if (!seen.add(key)) {
      return RowPlan.duplicate("semester");
    }
    AcademicTerm existing = termsById.get(term.id());
    Patch<String> start = Patch.of(request.startDate());
    Patch<String> end = Patch.of(request.endDate());
    AcademicTerm after =
        existing == null ? term : existing.edit(start, end, Patch.absent(), actor.id(), now);
    if (after.equals(existing)) {
      return RowPlan.skip(key);
    }
    after.requireCompatibleWith(termsById.values());
    termsById.put(after.id(), after);
    if (existing == null) {
      return RowPlan.create(key, () -> terms.create(actor, request));
    }
    AcademicTermPatch patch = new AcademicTermPatch(start, end, Patch.absent());
    return RowPlan.update(
        key, () -> terms.update(actor, existing.id(), existing.audit().version(), patch));
  }

  private RowPlan event(
      CurrentUser actor,
      Map<String, String> line,
      Map<String, CalendarEvent> eventsByKey,
      Set<String> seen,
      Instant now) {
    NewCalendarEvent request =
        new NewCalendarEvent(
            line.get("record_type"),
            line.get("start_date"),
            line.get("end_date"),
            line.get("description"),
            line.get("follows_weekday"));
    CalendarEvent event =
        CalendarEvent.create(
            store.newCalendarEventId(),
            request.type(),
            request.startDate(),
            request.endDate(),
            request.description(),
            request.followsWeekday(),
            actor.id(),
            now);
    String key = key(event);
    if (!seen.add(key)) {
      return RowPlan.duplicate("start_date");
    }
    CalendarEvent existing = eventsByKey.get(key);
    Patch<String> description = Patch.of(request.description());
    Patch<String> followsWeekday = Patch.of(request.followsWeekday());
    CalendarEvent after =
        existing == null
            ? event
            : existing.edit(
                Patch.absent(),
                Patch.absent(),
                description,
                followsWeekday,
                Patch.absent(),
                actor.id(),
                now);
    if (after.equals(existing)) {
      return RowPlan.skip(key);
    }
    after.requireCompatibleWith(eventsByKey.values());
    eventsByKey.put(key, after);
    if (existing == null) {
      return RowPlan.create(key, () -> events.create(actor, request));
    }
    CalendarEventPatch patch =
        new CalendarEventPatch(
            Patch.absent(), Patch.absent(), description, followsWeekday, Patch.absent());
    return RowPlan.update(
        key, () -> events.update(actor, existing.id(), existing.audit().version(), patch));
  }

  private static String key(CalendarEvent event) {
    return event.type() + "|" + event.startDate() + "|" + event.endDate();
  }

  private static RowPlan recordTypeColumn(RowPlan plan) {
    if (plan.errors().stream().noneMatch(error -> error.column().equals("type"))) {
      return plan;
    }
    return RowPlan.invalid(
        plan.errors().stream()
            .map(
                error ->
                    error.column().equals("type")
                        ? new CellError("record_type", error.code(), error.message())
                        : error)
            .toList());
  }
}
