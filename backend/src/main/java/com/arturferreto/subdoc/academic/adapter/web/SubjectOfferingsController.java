package com.arturferreto.subdoc.academic.adapter.web;

import static com.arturferreto.subdoc.academic.adapter.web.CoursesController.MERGE_PATCH_JSON;

import com.arturferreto.subdoc.academic.adapter.web.AcademicResponses.DeactivationImpact;
import com.arturferreto.subdoc.academic.adapter.web.AcademicResponses.SubjectOfferingResponse;
import com.arturferreto.subdoc.academic.application.GetRecordDeactivationImpact;
import com.arturferreto.subdoc.academic.application.ManageSubjectOfferings;
import com.arturferreto.subdoc.academic.application.ManageSubjectOfferings.NewSubjectOffering;
import com.arturferreto.subdoc.academic.domain.RecordKind;
import com.arturferreto.subdoc.academic.domain.SubjectOffering;
import com.arturferreto.subdoc.academic.domain.SubjectOfferingId;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.platform.web.IfMatch;
import com.arturferreto.subdoc.platform.web.MergePatch;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.Patch;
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
class SubjectOfferingsController {

  record SubjectOfferingInput(String classId, String subjectId) {}

  private final ManageSubjectOfferings offerings;
  private final GetRecordDeactivationImpact impact;

  SubjectOfferingsController(ManageSubjectOfferings offerings, GetRecordDeactivationImpact impact) {
    this.offerings = offerings;
    this.impact = impact;
  }

  @PostMapping("/v1/subject-offerings")
  ResponseEntity<SubjectOfferingResponse> create(
      @AuthenticationPrincipal CurrentUser actor, @RequestBody SubjectOfferingInput body) {
    SubjectOffering offering =
        offerings.create(actor, new NewSubjectOffering(body.classId(), body.subjectId()));
    return ResponseEntity.created(URI.create("/v1/subject-offerings/" + offering.id().value()))
        .body(SubjectOfferingResponse.of(offering));
  }

  @PatchMapping(path = "/v1/subject-offerings/{id}", consumes = MERGE_PATCH_JSON)
  ResponseEntity<SubjectOfferingResponse> update(
      @AuthenticationPrincipal CurrentUser actor,
      @PathVariable String id,
      @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
      @RequestBody JsonNode body) {
    long version = IfMatch.expectedVersion(ifMatch);
    MergePatch patch = MergePatch.of(body, Set.of("is_active")).required("is_active");
    Patch<Boolean> active = patch.flag("is_active");
    patch.validated();
    return ResponseEntity.ok(
        SubjectOfferingResponse.of(offerings.update(actor, offeringId(id), version, active)));
  }

  @GetMapping("/v1/subject-offerings/{id}/deactivation-impact")
  ResponseEntity<DeactivationImpact> deactivationImpact(@PathVariable String id) {
    long count =
        impact.futureSubstitutionsCount(RecordKind.SUBJECT_OFFERING, offeringId(id).value());
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(new DeactivationImpact(count));
  }

  private static SubjectOfferingId offeringId(String value) {
    return SubjectOfferingId.parse(value)
        .orElseThrow(
            () -> new DomainException(ProblemCode.NOT_FOUND, "The offering does not exist"));
  }
}
