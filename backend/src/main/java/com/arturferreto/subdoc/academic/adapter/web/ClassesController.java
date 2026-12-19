package com.arturferreto.subdoc.academic.adapter.web;

import static com.arturferreto.subdoc.academic.adapter.web.CoursesController.MERGE_PATCH_JSON;

import com.arturferreto.subdoc.academic.adapter.web.AcademicResponses.DeactivationImpact;
import com.arturferreto.subdoc.academic.adapter.web.AcademicResponses.SchoolClassResponse;
import com.arturferreto.subdoc.academic.application.GetRecordDeactivationImpact;
import com.arturferreto.subdoc.academic.application.ManageClasses;
import com.arturferreto.subdoc.academic.application.ManageClasses.ClassPatch;
import com.arturferreto.subdoc.academic.application.ManageClasses.NewClass;
import com.arturferreto.subdoc.academic.domain.ClassId;
import com.arturferreto.subdoc.academic.domain.RecordKind;
import com.arturferreto.subdoc.academic.domain.SchoolClass;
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
class ClassesController {

  record ClassInput(String courseId, String name, Integer year, Integer semester) {}

  private final ManageClasses classes;
  private final GetRecordDeactivationImpact impact;

  ClassesController(ManageClasses classes, GetRecordDeactivationImpact impact) {
    this.classes = classes;
    this.impact = impact;
  }

  @PostMapping("/v1/classes")
  ResponseEntity<SchoolClassResponse> create(
      @AuthenticationPrincipal CurrentUser actor, @RequestBody ClassInput body) {
    SchoolClass schoolClass =
        classes.create(
            actor, new NewClass(body.courseId(), body.name(), body.year(), body.semester()));
    return ResponseEntity.created(URI.create("/v1/classes/" + schoolClass.id().value()))
        .body(SchoolClassResponse.of(schoolClass));
  }

  @PatchMapping(path = "/v1/classes/{id}", consumes = MERGE_PATCH_JSON)
  ResponseEntity<SchoolClassResponse> update(
      @AuthenticationPrincipal CurrentUser actor,
      @PathVariable String id,
      @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
      @RequestBody JsonNode body) {
    long version = IfMatch.expectedVersion(ifMatch);
    MergePatch patch = MergePatch.of(body, Set.of("name", "year", "semester", "is_active"));
    ClassPatch changes =
        new ClassPatch(
            patch.text("name"),
            patch.integer("year"),
            patch.integer("semester"),
            patch.flag("is_active"));
    patch.validated();
    return ResponseEntity.ok(
        SchoolClassResponse.of(classes.update(actor, classId(id), version, changes)));
  }

  @GetMapping("/v1/classes/{id}/deactivation-impact")
  ResponseEntity<DeactivationImpact> deactivationImpact(@PathVariable String id) {
    long count = impact.futureSubstitutionsCount(RecordKind.SCHOOL_CLASS, classId(id).value());
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(new DeactivationImpact(count));
  }

  private static ClassId classId(String value) {
    return ClassId.parse(value)
        .orElseThrow(() -> new DomainException(ProblemCode.NOT_FOUND, "The class does not exist"));
  }
}
