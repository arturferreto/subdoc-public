package com.arturferreto.subdoc.academic.adapter.web;

import static com.arturferreto.subdoc.academic.adapter.web.CoursesController.MERGE_PATCH_JSON;

import com.arturferreto.subdoc.academic.adapter.web.AcademicResponses.DeactivationImpact;
import com.arturferreto.subdoc.academic.adapter.web.AcademicResponses.TeachingScheduleResult;
import com.arturferreto.subdoc.academic.application.GetRecordDeactivationImpact;
import com.arturferreto.subdoc.academic.application.ManageTeachingSchedules;
import com.arturferreto.subdoc.academic.application.ManageTeachingSchedules.LessonChange;
import com.arturferreto.subdoc.academic.application.ManageTeachingSchedules.NewTeachingSchedule;
import com.arturferreto.subdoc.academic.application.ManageTeachingSchedules.TeachingSchedulePatch;
import com.arturferreto.subdoc.academic.domain.RecordKind;
import com.arturferreto.subdoc.academic.domain.TeachingScheduleId;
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
class TeachingSchedulesController {

  record TeachingScheduleInput(
      String teacherId,
      String subjectOfferingId,
      String timeSlotId,
      String weekday,
      String validFrom,
      String validUntil) {}

  private final ManageTeachingSchedules lessons;
  private final GetRecordDeactivationImpact impact;

  TeachingSchedulesController(ManageTeachingSchedules lessons, GetRecordDeactivationImpact impact) {
    this.lessons = lessons;
    this.impact = impact;
  }

  @PostMapping("/v1/teaching-schedules")
  ResponseEntity<TeachingScheduleResult> create(
      @AuthenticationPrincipal CurrentUser actor, @RequestBody TeachingScheduleInput body) {
    LessonChange change =
        lessons.create(
            actor,
            new NewTeachingSchedule(
                body.teacherId(),
                body.subjectOfferingId(),
                body.timeSlotId(),
                body.weekday(),
                body.validFrom(),
                body.validUntil()));
    return ResponseEntity.created(
            URI.create("/v1/teaching-schedules/" + change.lesson().id().value()))
        .body(TeachingScheduleResult.of(change));
  }

  @PatchMapping(path = "/v1/teaching-schedules/{id}", consumes = MERGE_PATCH_JSON)
  ResponseEntity<TeachingScheduleResult> update(
      @AuthenticationPrincipal CurrentUser actor,
      @PathVariable String id,
      @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
      @RequestBody JsonNode body) {
    long version = IfMatch.expectedVersion(ifMatch);
    MergePatch patch = MergePatch.of(body, Set.of("valid_from", "valid_until", "is_active"));
    TeachingSchedulePatch changes =
        new TeachingSchedulePatch(
            patch.text("valid_from"), patch.text("valid_until"), patch.flag("is_active"));
    patch.validated();
    return ResponseEntity.ok(
        TeachingScheduleResult.of(lessons.update(actor, lessonId(id), version, changes)));
  }

  @GetMapping("/v1/teaching-schedules/{id}/deactivation-impact")
  ResponseEntity<DeactivationImpact> deactivationImpact(@PathVariable String id) {
    long count =
        impact.futureSubstitutionsCount(RecordKind.TEACHING_SCHEDULE, lessonId(id).value());
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(new DeactivationImpact(count));
  }

  private static TeachingScheduleId lessonId(String value) {
    return TeachingScheduleId.parse(value)
        .orElseThrow(() -> new DomainException(ProblemCode.NOT_FOUND, "The lesson does not exist"));
  }
}
