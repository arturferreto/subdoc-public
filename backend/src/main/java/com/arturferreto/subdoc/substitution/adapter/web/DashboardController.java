package com.arturferreto.subdoc.substitution.adapter.web;

import com.arturferreto.subdoc.substitution.application.ReadDashboard;
import com.arturferreto.subdoc.substitution.application.ReadDashboard.Dashboard;
import com.arturferreto.subdoc.substitution.application.ReadDashboard.DashboardQuery;
import com.arturferreto.subdoc.substitution.application.ReadDashboard.Next;
import com.arturferreto.subdoc.substitution.application.ReadDashboard.Pending;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@PreAuthorize("hasRole('ADMIN')")
class DashboardController {

  private final ReadDashboard dashboard;

  DashboardController(ReadDashboard dashboard) {
    this.dashboard = dashboard;
  }

  @GetMapping("/v1/dashboard")
  ResponseEntity<Map<String, Object>> dashboard(
      @RequestParam(name = "period", required = false) String period,
      @RequestParam(name = "date_from", required = false) String dateFrom,
      @RequestParam(name = "date_to", required = false) String dateTo,
      @RequestParam(name = "teacher_id", required = false) String teacherId,
      @RequestParam(name = "course_id", required = false) String courseId,
      @RequestParam(name = "class_id", required = false) String classId,
      @RequestParam(name = "subject_id", required = false) String subjectId,
      @RequestParam(name = "substitution_type", required = false) String substitutionType) {
    Dashboard d =
        dashboard.dashboard(
            new DashboardQuery(
                period,
                dateFrom,
                dateTo,
                teacherId,
                courseId,
                classId,
                subjectId,
                substitutionType));
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("period_start", d.periodStart().toString());
    body.put("period_end", d.periodEnd().toString());
    body.put("previous_period_start", d.previousStart().toString());
    body.put("previous_period_end", d.previousEnd().toString());
    body.put("current_period_in_progress", d.inProgress());
    body.put("term_id", d.termId());
    body.put("total_count", d.totalCount());
    body.put("current_count", d.currentCount());
    body.put("previous_count", d.previousCount());
    body.put("class_swap_count", d.classSwapCount());
    body.put("previous_class_swap_count", d.previousClassSwapCount());
    body.put("delta_percent", d.deltaPercent());
    body.put("overdue_count", d.overdueCount());
    body.put("requesters_count", d.requesters().size());
    body.put(
        "requesters",
        d.requesters().stream()
            .map(
                r ->
                    Map.of(
                        "teacher_id", r.id().value(), "teacher_name", r.name(), "count", r.count()))
            .toList());
    body.put(
        "teacher",
        d.teacher() == null
            ? null
            : Map.of(
                "teacher_id", d.teacher().id().value(),
                "teacher_name", d.teacher().name(),
                "requested_count", d.teacher().requested(),
                "performed_count", d.teacher().performed()));
    body.put("bucket", d.bucket().name());
    body.put(
        "series",
        d.series().stream()
            .map(bar -> Map.of("bucket_start", bar.start().toString(), "count", bar.count()))
            .toList());
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
  }

  @GetMapping("/v1/dashboard/pending")
  ResponseEntity<Map<String, Object>> pending() {
    Pending pending = dashboard.pending();
    Next next = pending.nextWithoutSubstitute();
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("without_substitute_count", pending.withoutSubstitute());
    body.put("overdue_count", pending.overdue());
    body.put("review_required_count", pending.reviewRequired());
    body.put(
        "next_without_substitute",
        next == null
            ? null
            : Map.of("date", next.date().toString(), "start_time", next.startTime().toString()));
    return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
  }
}
