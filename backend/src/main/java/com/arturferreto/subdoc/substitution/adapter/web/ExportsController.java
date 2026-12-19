package com.arturferreto.subdoc.substitution.adapter.web;

import com.arturferreto.subdoc.substitution.application.ExportSubstitutions;
import com.arturferreto.subdoc.substitution.application.ExportSubstitutions.ExportQuery;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import org.springframework.context.MessageSource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@PreAuthorize("hasRole('ADMIN')")
class ExportsController {

  private static final MediaType CSV = new MediaType("text", "csv", StandardCharsets.UTF_8);

  private final ExportSubstitutions export;
  private final MessageSource messages;
  private final Clock clock;

  ExportsController(ExportSubstitutions export, MessageSource messages, Clock clock) {
    this.export = export;
    this.messages = messages;
    this.clock = clock;
  }

  @GetMapping("/v1/exports/substitutions/summary")
  ResponseEntity<Map<String, Object>> summary(
      @RequestParam(name = "date_from", required = false) String dateFrom,
      @RequestParam(name = "date_to", required = false) String dateTo,
      @RequestParam(name = "teacher_id", required = false) String teacherId,
      @RequestParam(name = "course_id", required = false) String courseId,
      @RequestParam(name = "class_id", required = false) String classId,
      @RequestParam(name = "subject_id", required = false) String subjectId,
      @RequestParam(name = "status", required = false) List<String> statuses,
      @RequestParam(name = "include_cancelled", required = false) String includeCancelled,
      @RequestParam(name = "substitution_type", required = false) String substitutionType) {
    long count =
        export.count(
            new ExportQuery(
                dateFrom,
                dateTo,
                teacherId,
                courseId,
                classId,
                subjectId,
                statuses,
                includeCancelled,
                substitutionType));
    return ResponseEntity.ok()
        .cacheControl(CacheControl.noStore())
        .body(Map.of("total_count", count));
  }

  @GetMapping("/v1/exports/substitutions.csv")
  ResponseEntity<byte[]> csv(
      @RequestParam(name = "date_from", required = false) String dateFrom,
      @RequestParam(name = "date_to", required = false) String dateTo,
      @RequestParam(name = "teacher_id", required = false) String teacherId,
      @RequestParam(name = "course_id", required = false) String courseId,
      @RequestParam(name = "class_id", required = false) String classId,
      @RequestParam(name = "subject_id", required = false) String subjectId,
      @RequestParam(name = "status", required = false) List<String> statuses,
      @RequestParam(name = "include_cancelled", required = false) String includeCancelled,
      @RequestParam(name = "substitution_type", required = false) String substitutionType) {
    String csv =
        SubstitutionsCsv.of(
            export.export(
                new ExportQuery(
                    dateFrom,
                    dateTo,
                    teacherId,
                    courseId,
                    classId,
                    subjectId,
                    statuses,
                    includeCancelled,
                    substitutionType)),
            messages,
            clock.getZone());
    return ResponseEntity.ok()
        .contentType(CSV)
        .cacheControl(CacheControl.noStore())
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment().filename(fileName(dateFrom, dateTo)).build().toString())
        .body(csv.getBytes(StandardCharsets.UTF_8));
  }

  private static String fileName(String from, String to) {
    if (from != null && to != null) {
      return "substituicoes_" + from + "_" + to + ".csv";
    }
    if (from != null) {
      return "substituicoes_desde_" + from + ".csv";
    }
    return to != null ? "substituicoes_ate_" + to + ".csv" : "substituicoes.csv";
  }
}
