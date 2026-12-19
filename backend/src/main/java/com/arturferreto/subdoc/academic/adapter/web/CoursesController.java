package com.arturferreto.subdoc.academic.adapter.web;

import com.arturferreto.subdoc.academic.adapter.web.AcademicResponses.CourseResponse;
import com.arturferreto.subdoc.academic.adapter.web.AcademicResponses.DeactivationImpact;
import com.arturferreto.subdoc.academic.application.GetRecordDeactivationImpact;
import com.arturferreto.subdoc.academic.application.ManageCourses;
import com.arturferreto.subdoc.academic.application.ManageCourses.CoursePatch;
import com.arturferreto.subdoc.academic.application.ManageCourses.NewCourse;
import com.arturferreto.subdoc.academic.domain.Course;
import com.arturferreto.subdoc.academic.domain.CourseId;
import com.arturferreto.subdoc.academic.domain.RecordKind;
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
class CoursesController {

  static final String MERGE_PATCH_JSON = "application/merge-patch+json";

  record CourseInput(String name, String acronym) {}

  private final ManageCourses courses;
  private final GetRecordDeactivationImpact impact;

  CoursesController(ManageCourses courses, GetRecordDeactivationImpact impact) {
    this.courses = courses;
    this.impact = impact;
  }

  @PostMapping("/v1/courses")
  ResponseEntity<CourseResponse> create(
      @AuthenticationPrincipal CurrentUser actor, @RequestBody CourseInput body) {
    Course course = courses.create(actor, new NewCourse(body.name(), body.acronym()));
    return ResponseEntity.created(URI.create("/v1/courses/" + course.id().value()))
        .body(CourseResponse.of(course));
  }

  @PatchMapping(path = "/v1/courses/{id}", consumes = MERGE_PATCH_JSON)
  ResponseEntity<CourseResponse> update(
      @AuthenticationPrincipal CurrentUser actor,
      @PathVariable String id,
      @RequestHeader(name = HttpHeaders.IF_MATCH, required = false) String ifMatch,
      @RequestBody JsonNode body) {
    long version = IfMatch.expectedVersion(ifMatch);
    MergePatch patch = MergePatch.of(body, Set.of("name", "acronym", "is_active"));
    CoursePatch changes =
        new CoursePatch(patch.text("name"), patch.text("acronym"), patch.flag("is_active"));
    patch.validated();
    return ResponseEntity.ok(
        CourseResponse.of(courses.update(actor, courseId(id), version, changes)));
  }

  @GetMapping("/v1/courses/{id}/deactivation-impact")
  ResponseEntity<DeactivationImpact> deactivationImpact(@PathVariable String id) {
    long count = impact.futureSubstitutionsCount(RecordKind.COURSE, courseId(id).value());
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(new DeactivationImpact(count));
  }

  private static CourseId courseId(String value) {
    return CourseId.parse(value)
        .orElseThrow(() -> new DomainException(ProblemCode.NOT_FOUND, "The course does not exist"));
  }
}
