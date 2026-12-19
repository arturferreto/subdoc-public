package com.arturferreto.subdoc.academic.adapter.web;

import com.arturferreto.subdoc.academic.adapter.web.AcademicResponses.ScheduleOccurrenceResponse;
import com.arturferreto.subdoc.academic.application.ListTeacherScheduleOccurrences;
import com.arturferreto.subdoc.academic.application.port.SubstitutionReferences.Commitment;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.LocalDate;
import java.util.List;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class ScheduleOccurrencesController {

  record OccurrencesResponse(
      List<ScheduleOccurrenceResponse> items,
      @JsonInclude(JsonInclude.Include.NON_NULL) List<CommitmentResponse> substituteCommitments) {}

  record CommitmentResponse(
      String substitutionId,
      String status,
      String side,
      LocalDate date,
      String startTime,
      String endTime,
      String subjectName,
      String className,
      String teacherName) {

    static CommitmentResponse of(Commitment c) {
      return new CommitmentResponse(
          c.substitutionId(),
          c.status(),
          c.side(),
          c.date(),
          c.range().start().toString(),
          c.range().end().toString(),
          c.subjectName(),
          c.className(),
          c.teacherName());
    }
  }

  private final ListTeacherScheduleOccurrences occurrences;

  ScheduleOccurrencesController(ListTeacherScheduleOccurrences occurrences) {
    this.occurrences = occurrences;
  }

  @GetMapping("/v1/teachers/{teacherId}/schedule-occurrences")
  ResponseEntity<OccurrencesResponse> list(
      @AuthenticationPrincipal CurrentUser actor,
      @PathVariable String teacherId,
      @RequestParam(name = "date_from", required = false) String dateFrom,
      @RequestParam(name = "date_to", required = false) String dateTo,
      @RequestParam(name = "class_id", required = false) String classId,
      @RequestParam(name = "for_substitution_id", required = false) String forSubstitutionId,
      @RequestParam(name = "substitute_commitments", defaultValue = "false")
          boolean substituteCommitments) {
    List<ScheduleOccurrenceResponse> items =
        occurrences.list(teacherId, dateFrom, dateTo, classId).stream()
            .map(ScheduleOccurrenceResponse::of)
            .toList();
    List<CommitmentResponse> commitments =
        substituteCommitments
            ? occurrences.commitments(actor, teacherId, dateFrom, dateTo).stream()
                .map(CommitmentResponse::of)
                .toList()
            : null;
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(new OccurrencesResponse(items, commitments));
  }
}
