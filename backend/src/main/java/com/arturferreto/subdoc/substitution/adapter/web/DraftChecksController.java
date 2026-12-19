package com.arturferreto.subdoc.substitution.adapter.web;

import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.platform.web.MergePatch;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.substitution.application.CreateSubstitution.SwapInput;
import com.arturferreto.subdoc.substitution.application.ListSubstituteCandidates;
import com.arturferreto.subdoc.substitution.application.ListSubstituteCandidates.Candidate;
import com.arturferreto.subdoc.substitution.application.ListSubstituteCandidates.CandidatesQuery;
import com.arturferreto.subdoc.substitution.application.ValidateSubstitutionDraft;
import com.arturferreto.subdoc.substitution.application.ValidateSubstitutionDraft.Draft;
import com.arturferreto.subdoc.substitution.application.ValidateSubstitutionDraft.Result;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.JsonNode;

@RestController
class DraftChecksController {

  record CandidatesRequest(
      String mode,
      String requesterId,
      String subjectOfferingId,
      String date,
      List<String> timeSlotIds,
      String excludeSubstitutionId) {}

  private static final Set<String> VALIDATE_FIELDS =
      Set.of(
          "substitution_id",
          "requester_id",
          "subject_offering_id",
          "substitution_date",
          "time_slot_ids",
          "substitution_type",
          "substitute_teacher_id",
          "class_swap");

  static final Set<String> SWAP_FIELDS =
      Set.of("swap_teacher_id", "swap_subject_offering_id", "swap_date", "swap_time_slot_ids");

  private final ValidateSubstitutionDraft validate;
  private final ListSubstituteCandidates candidates;

  DraftChecksController(ValidateSubstitutionDraft validate, ListSubstituteCandidates candidates) {
    this.validate = validate;
    this.candidates = candidates;
  }

  @PostMapping("/v1/substitutions/validate")
  ResponseEntity<Map<String, Object>> validate(
      @AuthenticationPrincipal CurrentUser actor, @RequestBody JsonNode body) {
    MergePatch fields = MergePatch.of(body, VALIDATE_FIELDS);
    MergePatch swap = fields.object("class_swap", SWAP_FIELDS).value();
    Draft draft =
        new Draft(
            fields.text("substitution_id").value(),
            fields.text("requester_id").value(),
            fields.text("subject_offering_id").value(),
            fields.text("substitution_date").value(),
            fields.texts("time_slot_ids").value(),
            fields.text("substitution_type").value(),
            fields.text("substitute_teacher_id"),
            swap == null ? null : swapInput(swap));
    fields.validated();
    Result result = validate.validate(actor, draft);
    Map<String, Object> response = new LinkedHashMap<>();
    response.put("valid", result.valid());
    response.put("conflicts", result.conflicts());
    response.put(
        "field_errors",
        result.fieldErrors().stream().map(DraftChecksController::fieldError).toList());
    response.put("requires_reconfirmation", result.requiresReconfirmation());
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(response);
  }

  @PostMapping("/v1/substitutions/candidates")
  ResponseEntity<Map<String, Object>> candidates(
      @AuthenticationPrincipal CurrentUser actor, @RequestBody CandidatesRequest body) {
    List<Candidate> found =
        candidates.list(
            actor,
            new CandidatesQuery(
                body.mode(),
                body.requesterId(),
                body.subjectOfferingId(),
                body.date(),
                body.timeSlotIds(),
                body.excludeSubstitutionId()));
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(Map.of("items", found.stream().map(DraftChecksController::candidate).toList()));
  }

  static SwapInput swapInput(MergePatch swap) {
    return new SwapInput(
        swap.text("swap_teacher_id").value(),
        swap.text("swap_subject_offering_id").value(),
        swap.text("swap_date").value(),
        swap.texts("swap_time_slot_ids").value());
  }

  private static Map<String, Object> candidate(Candidate candidate) {
    Map<String, Object> item = new LinkedHashMap<>();
    item.put("teacher_id", candidate.member().id().value());
    item.put("name", candidate.member().name());
    item.put("email", candidate.member().email());
    item.put("photo_url", candidate.member().photoUrl());
    item.put("available", candidate.available());
    item.put("reason_code", candidate.available() ? null : candidate.conflict().code().name());
    item.put(
        "reason_message", candidate.available() ? null : candidate.conflictItem().get("message"));
    item.put("conflict", candidate.conflictItem());
    return item;
  }

  private static Map<String, Object> fieldError(FieldViolation violation) {
    return Map.of(
        "field",
        violation.field(),
        "code",
        violation.code().name(),
        "message",
        violation.message());
  }
}
