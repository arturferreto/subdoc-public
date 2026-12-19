package com.arturferreto.subdoc.academic.adapter.web;

import static com.arturferreto.subdoc.academic.adapter.web.CoursesController.MERGE_PATCH_JSON;

import com.arturferreto.subdoc.academic.adapter.web.AcademicResponses.AcademicTermResponse;
import com.arturferreto.subdoc.academic.adapter.web.AcademicResponses.CalendarEventResult;
import com.arturferreto.subdoc.academic.application.ManageAcademicTerms;
import com.arturferreto.subdoc.academic.application.ManageAcademicTerms.AcademicTermPatch;
import com.arturferreto.subdoc.academic.application.ManageAcademicTerms.NewAcademicTerm;
import com.arturferreto.subdoc.academic.application.ManageCalendarEvents;
import com.arturferreto.subdoc.academic.application.ManageCalendarEvents.CalendarEventPatch;
import com.arturferreto.subdoc.academic.application.ManageCalendarEvents.EventChange;
import com.arturferreto.subdoc.academic.application.ManageCalendarEvents.NewCalendarEvent;
import com.arturferreto.subdoc.academic.domain.AcademicTerm;
import com.arturferreto.subdoc.academic.domain.AcademicTermId;
import com.arturferreto.subdoc.academic.domain.CalendarEventId;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.platform.web.IfMatch;
import com.arturferreto.subdoc.platform.web.MergePatch;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.net.URI;
import java.util.Set;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

@RestController
@PreAuthorize("hasRole('ADMIN')")
class AcademicCalendarController {

  record AcademicTermInput(Integer year, Integer semester, String startDate, String endDate) {}

  record CalendarEventInput(
      String type, String startDate, String endDate, String description, String followsWeekday) {}

  private final ManageAcademicTerms terms;
  private final ManageCalendarEvents events;

  AcademicCalendarController(ManageAcademicTerms terms, ManageCalendarEvents events) {
    this.terms = terms;
    this.events = events;
  }

  @PostMapping("/v1/academic-terms")
  ResponseEntity<AcademicTermResponse> createTerm(
      @AuthenticationPrincipal CurrentUser actor, @RequestBody AcademicTermInput body) {
    AcademicTerm term =
        terms.create(
            actor,
            new NewAcademicTerm(body.year(), body.semester(), body.startDate(), body.endDate()));
    return ResponseEntity.created(URI.create("/v1/academic-terms/" + term.id().value()))
        .body(AcademicTermResponse.of(term));
  }

  @PatchMapping(path = "/v1/academic-terms/{id}", consumes = MERGE_PATCH_JSON)
  ResponseEntity<AcademicTermResponse> updateTerm(
      @AuthenticationPrincipal CurrentUser actor,
      @PathVariable String id,
      @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
      @RequestBody JsonNode body) {
    long version = IfMatch.expectedVersion(ifMatch);
    MergePatch patch = MergePatch.of(body, Set.of("start_date", "end_date", "is_active"));
    AcademicTermPatch changes =
        new AcademicTermPatch(
            patch.text("start_date"), patch.text("end_date"), patch.flag("is_active"));
    patch.validated();
    AcademicTermId termId =
        AcademicTermId.parse(id)
            .orElseThrow(
                () -> new DomainException(ProblemCode.NOT_FOUND, "The term does not exist"));
    return ResponseEntity.ok(
        AcademicTermResponse.of(terms.update(actor, termId, version, changes)));
  }

  @PostMapping("/v1/calendar-events")
  ResponseEntity<CalendarEventResult> createEvent(
      @AuthenticationPrincipal CurrentUser actor, @RequestBody CalendarEventInput body) {
    EventChange change =
        events.create(
            actor,
            new NewCalendarEvent(
                body.type(),
                body.startDate(),
                body.endDate(),
                body.description(),
                body.followsWeekday()));
    return ResponseEntity.created(URI.create("/v1/calendar-events/" + change.event().id().value()))
        .body(CalendarEventResult.of(change));
  }

  @PatchMapping(path = "/v1/calendar-events/{id}", consumes = MERGE_PATCH_JSON)
  ResponseEntity<CalendarEventResult> updateEvent(
      @AuthenticationPrincipal CurrentUser actor,
      @PathVariable String id,
      @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
      @RequestBody JsonNode body) {
    long version = IfMatch.expectedVersion(ifMatch);
    MergePatch patch =
        MergePatch.of(
            body, Set.of("start_date", "end_date", "description", "follows_weekday", "is_active"));
    CalendarEventPatch changes =
        new CalendarEventPatch(
            patch.text("start_date"),
            patch.text("end_date"),
            patch.text("description"),
            patch.text("follows_weekday"),
            patch.flag("is_active"));
    patch.validated();
    CalendarEventId eventId =
        CalendarEventId.parse(id)
            .orElseThrow(
                () -> new DomainException(ProblemCode.NOT_FOUND, "The event does not exist"));
    return ResponseEntity.ok(
        CalendarEventResult.of(events.update(actor, eventId, version, changes)));
  }
}
