package com.arturferreto.subdoc.substitution.adapter.web;

import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.platform.web.IfMatch;
import com.arturferreto.subdoc.platform.web.MergePatch;
import com.arturferreto.subdoc.shared.domain.Patch;
import com.arturferreto.subdoc.substitution.application.AnswerSubstitution;
import com.arturferreto.subdoc.substitution.application.CancelSubstitution;
import com.arturferreto.subdoc.substitution.application.CreateSubstitution;
import com.arturferreto.subdoc.substitution.application.CreateSubstitution.NewSubstitution;
import com.arturferreto.subdoc.substitution.application.CreateSubstitution.SwapInput;
import com.arturferreto.subdoc.substitution.application.GetSubstitution;
import com.arturferreto.subdoc.substitution.application.GetSubstitution.SubstitutionView;
import com.arturferreto.subdoc.substitution.application.ReopenSubstitution;
import com.arturferreto.subdoc.substitution.application.SearchSubstitutions;
import com.arturferreto.subdoc.substitution.application.SearchSubstitutions.Page;
import com.arturferreto.subdoc.substitution.application.SearchSubstitutions.SearchQuery;
import com.arturferreto.subdoc.substitution.application.UpdateSubstitution;
import com.arturferreto.subdoc.substitution.application.UpdateSubstitution.SubstitutionPatch;
import com.arturferreto.subdoc.substitution.application.UpdateSubstitution.Updated;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import java.net.URI;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

@RestController
class SubstitutionsController {

  record CreateSubstitutionRequest(
      String requesterId,
      String subjectOfferingId,
      String substitutionDate,
      List<String> timeSlotIds,
      String justification,
      String substitutionType,
      Boolean hasActivityDeclaration,
      String substituteTeacherId,
      ClassSwapRequest classSwap) {}

  record ClassSwapRequest(
      String swapTeacherId,
      String swapSubjectOfferingId,
      String swapDate,
      List<String> swapTimeSlotIds) {

    SwapInput input() {
      return new SwapInput(swapTeacherId, swapSubjectOfferingId, swapDate, swapTimeSlotIds);
    }
  }

  record CancelRequest(String cancellationReason) {}

  record DeclineRequest(String declineReason) {}

  record WithdrawRequest(String reason) {}

  record ChangeSubstituteRequest(
      String substituteTeacherId, ClassSwapRequest classSwap, Boolean hasActivityDeclaration) {}

  record JustificationRequest(String justification, Boolean hasActivityDeclaration) {}

  private static final Set<String> PATCH_FIELDS =
      Set.of(
          "subject_offering_id",
          "substitution_date",
          "time_slot_ids",
          "justification",
          "substitution_type",
          "has_activity_declaration",
          "substitute_teacher_id",
          "class_swap");

  private final CreateSubstitution create;
  private final GetSubstitution get;
  private final CancelSubstitution cancel;
  private final ReopenSubstitution reopen;
  private final UpdateSubstitution update;
  private final AnswerSubstitution answer;
  private final SearchSubstitutions search;

  SubstitutionsController(
      CreateSubstitution create,
      GetSubstitution get,
      CancelSubstitution cancel,
      ReopenSubstitution reopen,
      UpdateSubstitution update,
      AnswerSubstitution answer,
      SearchSubstitutions search) {
    this.create = create;
    this.get = get;
    this.cancel = cancel;
    this.reopen = reopen;
    this.update = update;
    this.answer = answer;
    this.search = search;
  }

  @GetMapping("/v1/substitutions")
  ResponseEntity<Map<String, Object>> search(
      @RequestParam(name = "date_from", required = false) String dateFrom,
      @RequestParam(name = "date_to", required = false) String dateTo,
      @RequestParam(name = "teacher_id", required = false) String teacherId,
      @RequestParam(name = "course_id", required = false) String courseId,
      @RequestParam(name = "class_id", required = false) String classId,
      @RequestParam(name = "subject_id", required = false) String subjectId,
      @RequestParam(name = "status", required = false) List<String> statuses,
      @RequestParam(name = "substitution_type", required = false) String substitutionType,
      @RequestParam(name = "overdue", required = false) String overdue,
      @RequestParam(name = "review_required", required = false) String reviewRequired,
      @RequestParam(name = "cursor", required = false) String cursor,
      @RequestParam(name = "limit", required = false) String limit,
      @RequestParam(name = "leave_id", required = false) String leaveId,
      @RequestParam(name = "group_leaves", required = false) String groupLeaves) {
    Page page =
        search.search(
            new SearchQuery(
                dateFrom,
                dateTo,
                teacherId,
                courseId,
                classId,
                subjectId,
                statuses,
                substitutionType,
                overdue,
                reviewRequired,
                cursor,
                limit,
                leaveId,
                groupLeaves));
    Map<String, Object> body = new LinkedHashMap<>();
    body.put(
        "items",
        page.items().stream()
            .map(item -> SubstitutionResponses.summary(item, page.leaves()))
            .toList());
    body.put("next_cursor", page.nextCursor());
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
  }

  @PostMapping("/v1/substitutions")
  ResponseEntity<Map<String, Object>> create(
      @AuthenticationPrincipal CurrentUser actor,
      @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey,
      @RequestBody CreateSubstitutionRequest body) {
    Substitution created =
        create.create(
            actor,
            idempotencyKey,
            new NewSubstitution(
                body.requesterId(),
                body.subjectOfferingId(),
                body.substitutionDate(),
                body.timeSlotIds(),
                body.justification(),
                body.substitutionType(),
                body.hasActivityDeclaration(),
                body.substituteTeacherId(),
                body.classSwap() == null ? null : body.classSwap().input()));
    return ResponseEntity.created(URI.create("/v1/substitutions/" + created.id().value()))
        .eTag(SubstitutionResponses.etag(created))
        .body(SubstitutionResponses.of(GetSubstitution.view(actor, created)));
  }

  @PatchMapping(path = "/v1/substitutions/{id}", consumes = "application/merge-patch+json")
  ResponseEntity<Map<String, Object>> update(
      @AuthenticationPrincipal CurrentUser actor,
      @PathVariable String id,
      @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
      @RequestBody JsonNode body) {
    long version = IfMatch.expectedVersion(ifMatch);
    MergePatch patch = MergePatch.of(body, PATCH_FIELDS);
    Patch<MergePatch> swap = patch.object("class_swap", DraftChecksController.SWAP_FIELDS);
    SubstitutionPatch changes =
        new SubstitutionPatch(
            patch.text("subject_offering_id"),
            patch.text("substitution_date"),
            patch.texts("time_slot_ids"),
            patch.text("justification"),
            patch.flag("has_activity_declaration"),
            patch.text("substitution_type"),
            patch.text("substitute_teacher_id"),
            !swap.present()
                ? Patch.absent()
                : Patch.of(
                    swap.value() == null ? null : DraftChecksController.swapInput(swap.value())));
    patch.validated();
    Updated updated = update.update(actor, id, version, changes);
    return commandResult(actor, updated.substitution(), updated.requiresReconfirmation());
  }

  @PutMapping("/v1/substitutions/{id}/substitute")
  ResponseEntity<Map<String, Object>> changeSubstitute(
      @AuthenticationPrincipal CurrentUser actor,
      @PathVariable String id,
      @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
      @RequestBody ChangeSubstituteRequest body) {
    long version = IfMatch.expectedVersion(ifMatch);
    Updated updated =
        body.classSwap() != null
            ? update.changeSwap(
                actor, id, version, body.substituteTeacherId(), body.classSwap().input())
            : update.changeSubstitute(
                actor, id, version, body.substituteTeacherId(), body.hasActivityDeclaration());
    return commandResult(actor, updated.substitution(), updated.requiresReconfirmation());
  }

  @DeleteMapping("/v1/substitutions/{id}/substitute")
  ResponseEntity<Map<String, Object>> removeSubstitute(
      @AuthenticationPrincipal CurrentUser actor,
      @PathVariable String id,
      @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch) {
    long version = IfMatch.expectedVersion(ifMatch);
    Updated updated = update.removeSubstitute(actor, id, version);
    return commandResult(actor, updated.substitution(), updated.requiresReconfirmation());
  }

  @PutMapping("/v1/substitutions/{id}/justification")
  ResponseEntity<Map<String, Object>> justification(
      @AuthenticationPrincipal CurrentUser actor,
      @PathVariable String id,
      @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
      @RequestBody JustificationRequest body) {
    long version = IfMatch.expectedVersion(ifMatch);
    Updated updated =
        update.updateJustification(
            actor, id, version, body.justification(), body.hasActivityDeclaration());
    return commandResult(actor, updated.substitution(), false);
  }

  @PostMapping("/v1/substitutions/{id}/cancel")
  ResponseEntity<Map<String, Object>> cancel(
      @AuthenticationPrincipal CurrentUser actor,
      @PathVariable String id,
      @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
      @RequestBody CancelRequest body) {
    long version = IfMatch.expectedVersion(ifMatch);
    return commandResult(
        actor, cancel.cancel(actor, id, version, body.cancellationReason()), false);
  }

  @PostMapping("/v1/substitutions/{id}/accept")
  ResponseEntity<Map<String, Object>> accept(
      @AuthenticationPrincipal CurrentUser actor,
      @PathVariable String id,
      @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch) {
    long version = IfMatch.expectedVersion(ifMatch);
    return answered(actor, answer.accept(actor, id, version));
  }

  @PostMapping("/v1/substitutions/{id}/volunteer")
  ResponseEntity<Map<String, Object>> volunteer(
      @AuthenticationPrincipal CurrentUser actor,
      @PathVariable String id,
      @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch) {
    long version = IfMatch.expectedVersion(ifMatch);
    return answered(actor, answer.volunteer(actor, id, version));
  }

  @PostMapping("/v1/substitutions/{id}/decline")
  ResponseEntity<Map<String, Object>> decline(
      @AuthenticationPrincipal CurrentUser actor,
      @PathVariable String id,
      @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
      @RequestBody DeclineRequest body) {
    long version = IfMatch.expectedVersion(ifMatch);
    return answered(actor, answer.decline(actor, id, version, body.declineReason()));
  }

  @PostMapping("/v1/substitutions/{id}/withdraw")
  ResponseEntity<Map<String, Object>> withdraw(
      @AuthenticationPrincipal CurrentUser actor,
      @PathVariable String id,
      @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
      @RequestBody WithdrawRequest body) {
    long version = IfMatch.expectedVersion(ifMatch);
    return answered(actor, answer.withdraw(actor, id, version, body.reason()));
  }

  private static ResponseEntity<Map<String, Object>> answered(
      CurrentUser actor, AnswerSubstitution.Answered answered) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put(
        "substitution",
        SubstitutionResponses.of(
            GetSubstitution.view(actor, answered.substitution(), answered.release())));
    body.put("requires_reconfirmation", false);
    body.put("acted_on_behalf", answered.actedOnBehalf());
    return ResponseEntity.ok().eTag(SubstitutionResponses.etag(answered.substitution())).body(body);
  }

  @PostMapping("/v1/substitutions/{id}/reopen")
  ResponseEntity<Map<String, Object>> reopen(
      @AuthenticationPrincipal CurrentUser actor,
      @PathVariable String id,
      @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch) {
    long version = IfMatch.expectedVersion(ifMatch);
    ReopenSubstitution.Reopened reopened = reopen.reopen(actor, id, version);
    Map<String, Object> body = commandResultBody(actor, reopened.substitution(), false);
    body.put("substitute_dropped", reopened.substituteDropped());
    return ResponseEntity.ok().eTag(SubstitutionResponses.etag(reopened.substitution())).body(body);
  }

  private static ResponseEntity<Map<String, Object>> commandResult(
      CurrentUser actor, Substitution substitution, boolean requiresReconfirmation) {
    return ResponseEntity.ok()
        .eTag(SubstitutionResponses.etag(substitution))
        .body(commandResultBody(actor, substitution, requiresReconfirmation));
  }

  private static Map<String, Object> commandResultBody(
      CurrentUser actor, Substitution substitution, boolean requiresReconfirmation) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("substitution", SubstitutionResponses.of(GetSubstitution.view(actor, substitution)));
    body.put("requires_reconfirmation", requiresReconfirmation);
    return body;
  }

  @GetMapping("/v1/substitutions/{id}")
  ResponseEntity<Map<String, Object>> get(
      @AuthenticationPrincipal CurrentUser actor, @PathVariable String id) {
    SubstitutionView view = get.get(actor, id);
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .eTag(SubstitutionResponses.etag(view.substitution()))
        .body(SubstitutionResponses.of(view));
  }
}
