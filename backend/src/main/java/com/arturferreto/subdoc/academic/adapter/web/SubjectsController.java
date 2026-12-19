package com.arturferreto.subdoc.academic.adapter.web;

import static com.arturferreto.subdoc.academic.adapter.web.CoursesController.MERGE_PATCH_JSON;

import com.arturferreto.subdoc.academic.adapter.web.AcademicResponses.DeactivationImpact;
import com.arturferreto.subdoc.academic.adapter.web.AcademicResponses.SubjectResponse;
import com.arturferreto.subdoc.academic.application.GetRecordDeactivationImpact;
import com.arturferreto.subdoc.academic.application.ManageSubjects;
import com.arturferreto.subdoc.academic.application.ManageSubjects.NewSubject;
import com.arturferreto.subdoc.academic.application.ManageSubjects.SubjectPatch;
import com.arturferreto.subdoc.academic.domain.RecordKind;
import com.arturferreto.subdoc.academic.domain.Subject;
import com.arturferreto.subdoc.academic.domain.SubjectId;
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
class SubjectsController {

  record SubjectInput(String name) {}

  private final ManageSubjects subjects;
  private final GetRecordDeactivationImpact impact;

  SubjectsController(ManageSubjects subjects, GetRecordDeactivationImpact impact) {
    this.subjects = subjects;
    this.impact = impact;
  }

  @PostMapping("/v1/subjects")
  ResponseEntity<SubjectResponse> create(
      @AuthenticationPrincipal CurrentUser actor, @RequestBody SubjectInput body) {
    Subject subject = subjects.create(actor, new NewSubject(body.name()));
    return ResponseEntity.created(URI.create("/v1/subjects/" + subject.id().value()))
        .body(SubjectResponse.of(subject));
  }

  @PatchMapping(path = "/v1/subjects/{id}", consumes = MERGE_PATCH_JSON)
  ResponseEntity<SubjectResponse> update(
      @AuthenticationPrincipal CurrentUser actor,
      @PathVariable String id,
      @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
      @RequestBody JsonNode body) {
    long version = IfMatch.expectedVersion(ifMatch);
    MergePatch patch = MergePatch.of(body, Set.of("name", "is_active"));
    SubjectPatch changes = new SubjectPatch(patch.text("name"), patch.flag("is_active"));
    patch.validated();
    return ResponseEntity.ok(
        SubjectResponse.of(subjects.update(actor, subjectId(id), version, changes)));
  }

  @GetMapping("/v1/subjects/{id}/deactivation-impact")
  ResponseEntity<DeactivationImpact> deactivationImpact(@PathVariable String id) {
    long count = impact.futureSubstitutionsCount(RecordKind.SUBJECT, subjectId(id).value());
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(new DeactivationImpact(count));
  }

  private static SubjectId subjectId(String value) {
    return SubjectId.parse(value)
        .orElseThrow(
            () -> new DomainException(ProblemCode.NOT_FOUND, "The subject does not exist"));
  }
}
