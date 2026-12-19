package com.arturferreto.subdoc.substitution.adapter.web;

import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.substitution.adapter.web.SubstitutionsController.CancelRequest;
import com.arturferreto.subdoc.substitution.adapter.web.SubstitutionsController.ClassSwapRequest;
import com.arturferreto.subdoc.substitution.application.CreateLeave;
import com.arturferreto.subdoc.substitution.application.CreateLeave.Created;
import com.arturferreto.subdoc.substitution.application.CreateLeave.NewLeave;
import com.arturferreto.subdoc.substitution.application.CreateLeave.NewLesson;
import com.arturferreto.subdoc.substitution.application.CreateSubstitution.LeaveLesson;
import com.arturferreto.subdoc.substitution.application.LeaveCommands;
import com.arturferreto.subdoc.substitution.application.LeaveCommands.AcceptItem;
import com.arturferreto.subdoc.substitution.application.LeaveCommands.LessonResult;
import com.arturferreto.subdoc.substitution.domain.LessonDrop;
import com.arturferreto.subdoc.substitution.domain.LessonProblem;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionSummary;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

@RestController
class LeavesController {

  record CreateLeaveRequest(
      String requesterId,
      String startDate,
      String endDate,
      String justification,
      Boolean hasActivityDeclaration,
      List<LeaveLessonRequest> lessons) {}

  record LeaveLessonRequest(
      String subjectOfferingId,
      String substitutionDate,
      List<String> timeSlotIds,
      String substitutionType,
      String substituteTeacherId,
      ClassSwapRequest classSwap) {

    NewLesson input() {
      return new NewLesson(
          subjectOfferingId,
          substitutionDate,
          timeSlotIds,
          substitutionType,
          substituteTeacherId,
          classSwap == null ? null : classSwap.input());
    }
  }

  record AcceptLeaveRequest(List<AcceptItemRequest> items) {}

  record AcceptItemRequest(String substitutionId, Long version) {}

  record JustificationRequest(String justification, Boolean hasActivityDeclaration) {}

  private final CreateLeave create;
  private final LeaveCommands commands;

  LeavesController(CreateLeave create, LeaveCommands commands) {
    this.create = create;
    this.commands = commands;
  }

  @PostMapping("/v1/leaves/{leaveId}/accept")
  ResponseEntity<Map<String, Object>> accept(
      @AuthenticationPrincipal CurrentUser actor,
      @PathVariable String leaveId,
      @RequestBody AcceptLeaveRequest body) {
    return results(
        commands.accept(
            actor,
            leaveId,
            body.items() == null
                ? null
                : body.items().stream()
                    .map(
                        item ->
                            item == null
                                ? null
                                : new AcceptItem(item.substitutionId(), item.version()))
                    .toList()));
  }

  @PostMapping("/v1/leaves/{leaveId}/cancel")
  ResponseEntity<Map<String, Object>> cancel(
      @AuthenticationPrincipal CurrentUser actor,
      @PathVariable String leaveId,
      @RequestBody CancelRequest body) {
    return results(commands.cancel(actor, leaveId, body.cancellationReason()));
  }

  @PutMapping("/v1/leaves/{leaveId}/justification")
  ResponseEntity<Map<String, Object>> justification(
      @AuthenticationPrincipal CurrentUser actor,
      @PathVariable String leaveId,
      @RequestBody JustificationRequest body) {
    return results(
        commands.justify(actor, leaveId, body.justification(), body.hasActivityDeclaration()));
  }

  private static ResponseEntity<Map<String, Object>> results(List<LessonResult> results) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("results", results.stream().map(LeavesController::result).toList());
    return ResponseEntity.ok(body);
  }

  static Map<String, Object> result(LessonResult lesson) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("outcome", lesson.outcome().name());
    body.put("substitution_id", lesson.substitutionId());
    body.put(
        "substitution",
        lesson.substitution() == null
            ? null
            : SubstitutionResponses.summary(lesson.substitution()));
    body.put("dropped", null);
    body.put("dropped_teacher_id", null);
    body.put("dropped_teacher_name", null);
    body.put("problem", lesson.problem() == null ? null : problem(lesson.problem()));
    return body;
  }

  @PostMapping("/v1/leaves")
  ResponseEntity<Map<String, Object>> create(
      @AuthenticationPrincipal CurrentUser actor,
      @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
      @RequestBody CreateLeaveRequest body) {
    Created created =
        create.create(
            actor,
            idempotencyKey,
            new NewLeave(
                body.requesterId(),
                body.startDate(),
                body.endDate(),
                body.justification(),
                body.hasActivityDeclaration(),
                body.lessons() == null
                    ? null
                    : body.lessons().stream()
                        .map(lesson -> lesson == null ? null : lesson.input())
                        .toList()));
    Map<String, Object> response = new LinkedHashMap<>();
    response.put("leave", SubstitutionResponses.leave(created.leave()));
    response.put("results", created.results().stream().map(LeavesController::result).toList());
    return ResponseEntity.status(created.leave() == null ? HttpStatus.OK : HttpStatus.CREATED)
        .body(response);
  }

  static Map<String, Object> result(LeaveLesson lesson) {
    Substitution s = lesson.substitution();
    LessonDrop drop = lesson.drop();
    LessonProblem problem = s == null ? lesson.problem() : drop == null ? null : drop.problem();
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("outcome", lesson.outcome().name());
    body.put("substitution_id", s == null ? null : s.id().value());
    body.put(
        "substitution",
        s == null ? null : SubstitutionResponses.summary(SubstitutionSummary.of(s)));
    body.put("dropped", drop == null ? null : drop.kind().name());
    body.put("dropped_teacher_id", drop == null ? null : drop.teacherId().value());
    body.put("dropped_teacher_name", drop == null ? null : drop.teacherName());
    body.put("problem", problem == null ? null : problem(problem));
    return body;
  }

  private static Map<String, Object> problem(LessonProblem problem) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("code", problem.code().name());
    body.put("conflicts", problem.conflicts());
    body.put(
        "errors",
        problem.errors().stream()
            .map(
                error ->
                    Map.of(
                        "field", error.field(),
                        "code", error.code().name(),
                        "message", error.message()))
            .toList());
    return body;
  }
}
