package com.arturferreto.subdoc.academic.adapter.web;

import static com.arturferreto.subdoc.academic.adapter.web.CoursesController.MERGE_PATCH_JSON;

import com.arturferreto.subdoc.academic.adapter.web.AcademicResponses.DeactivationImpact;
import com.arturferreto.subdoc.academic.adapter.web.AcademicResponses.TimeSlotResponse;
import com.arturferreto.subdoc.academic.application.GetRecordDeactivationImpact;
import com.arturferreto.subdoc.academic.application.ManageTimeSlots;
import com.arturferreto.subdoc.academic.application.ManageTimeSlots.NewTimeSlot;
import com.arturferreto.subdoc.academic.application.ManageTimeSlots.TimeSlotEdit;
import com.arturferreto.subdoc.academic.application.ManageTimeSlots.TimeSlotPatch;
import com.arturferreto.subdoc.academic.domain.RecordKind;
import com.arturferreto.subdoc.academic.domain.TimeSlot;
import com.arturferreto.subdoc.academic.domain.TimeSlotId;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.platform.web.IfMatch;
import com.arturferreto.subdoc.platform.web.MergePatch;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.net.URI;
import java.util.Set;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

@RestController
@PreAuthorize("hasRole('ADMIN')")
class TimeSlotsController {

  record TimeSlotInput(
      String name, String shift, String startTime, String endTime, Integer order) {}

  private final ManageTimeSlots timeSlots;
  private final GetRecordDeactivationImpact impact;

  TimeSlotsController(ManageTimeSlots timeSlots, GetRecordDeactivationImpact impact) {
    this.timeSlots = timeSlots;
    this.impact = impact;
  }

  @PostMapping("/v1/time-slots")
  ResponseEntity<TimeSlotResponse> create(
      @AuthenticationPrincipal CurrentUser actor, @RequestBody TimeSlotInput body) {
    TimeSlot timeSlot =
        timeSlots.create(
            actor,
            new NewTimeSlot(
                body.name(), body.shift(), body.startTime(), body.endTime(), body.order()));
    return created(timeSlot);
  }

  @PatchMapping(path = "/v1/time-slots/{id}", consumes = MERGE_PATCH_JSON)
  ResponseEntity<TimeSlotResponse> update(
      @AuthenticationPrincipal CurrentUser actor,
      @PathVariable String id,
      @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
      @RequestBody JsonNode body) {
    long version = IfMatch.expectedVersion(ifMatch);
    MergePatch patch =
        MergePatch.of(
            body, Set.of("name", "shift", "start_time", "end_time", "order", "is_active"));
    TimeSlotPatch changes =
        new TimeSlotPatch(
            patch.text("name"),
            patch.text("shift"),
            patch.text("start_time"),
            patch.text("end_time"),
            patch.integer("order"),
            patch.flag("is_active"));
    patch.validated();
    TimeSlotEdit edit = timeSlots.update(actor, timeSlotId(id), version, changes);
    return edit.newVersion()
        ? created(edit.timeSlot())
        : ResponseEntity.ok(TimeSlotResponse.of(edit.timeSlot()));
  }

  @GetMapping("/v1/time-slots/{id}/deactivation-impact")
  ResponseEntity<DeactivationImpact> deactivationImpact(@PathVariable String id) {
    long count = impact.futureSubstitutionsCount(RecordKind.TIME_SLOT, timeSlotId(id).value());
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(new DeactivationImpact(count));
  }

  private static ResponseEntity<TimeSlotResponse> created(TimeSlot timeSlot) {
    return ResponseEntity.created(URI.create("/v1/time-slots/" + timeSlot.id().value()))
        .body(TimeSlotResponse.of(timeSlot));
  }

  private static TimeSlotId timeSlotId(String value) {
    return TimeSlotId.parse(value)
        .orElseThrow(
            () -> new DomainException(ProblemCode.NOT_FOUND, "The time slot does not exist"));
  }
}
