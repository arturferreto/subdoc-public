package com.arturferreto.subdoc.importing.adapter.web;

import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.importing.application.ManageImports;
import com.arturferreto.subdoc.importing.application.ManageImports.JobView;
import com.arturferreto.subdoc.importing.application.port.ImportStore.Page;
import com.arturferreto.subdoc.importing.domain.ImportJob;
import com.arturferreto.subdoc.importing.domain.ImportJob.Status;
import com.arturferreto.subdoc.importing.domain.ImportRow;
import com.arturferreto.subdoc.importing.domain.ImportRow.Action;
import com.arturferreto.subdoc.importing.domain.ImportRow.CellError;
import com.arturferreto.subdoc.importing.domain.ImportTexts;
import com.arturferreto.subdoc.importing.domain.ImportType;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.util.UriUtils;

@RestController
@PreAuthorize("hasRole('ADMIN')")
class ImportsController {

  @JsonInclude(JsonInclude.Include.NON_NULL)
  record RowResponse(
      int rowNumber, Map<String, String> data, Action action, List<CellError> errors) {

    static RowResponse of(ImportRow row) {
      return new RowResponse(row.number(), row.data(), row.action(), row.errors());
    }
  }

  record JobResponse(
      String id,
      ImportType importType,
      Status status,
      String fileName,
      int totalRows,
      int validRows,
      int errorRows,
      int newRows,
      int updateRows,
      int persistedRows,
      List<RowResponse> preview,
      Instant createdAt,
      Instant updatedAt) {

    static JobResponse of(JobView view) {
      ImportJob job = view.job();
      return new JobResponse(
          job.id(),
          job.type(),
          job.status(),
          job.fileName(),
          job.totalRows(),
          job.totalRows() - job.errorRows(),
          job.errorRows(),
          job.newRows(),
          job.updateRows(),
          job.persistedRows(),
          view.preview().stream().map(RowResponse::of).toList(),
          job.createdAt(),
          job.updatedAt());
    }
  }

  record RowsResponse(List<RowResponse> items, String nextCursor) {}

  private final ManageImports imports;

  ImportsController(ManageImports imports) {
    this.imports = imports;
  }

  @PostMapping(path = "/v1/imports", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
  ResponseEntity<JobResponse> start(
      @AuthenticationPrincipal CurrentUser actor,
      @RequestPart(name = "file", required = false) MultipartFile file,
      @RequestParam(name = "import_type", required = false) String importType)
      throws IOException {
    JobView view =
        imports.start(
            actor,
            importType,
            file == null ? null : fileName(file.getOriginalFilename()),
            file == null ? null : file.getBytes());
    return ResponseEntity.created(URI.create("/v1/imports/" + view.job().id()))
        .body(JobResponse.of(view));
  }

  @GetMapping("/v1/imports/{id}")
  JobResponse job(@PathVariable String id) {
    return JobResponse.of(imports.job(id));
  }

  @GetMapping("/v1/imports/{id}/rows")
  RowsResponse rows(
      @PathVariable String id,
      @RequestParam(name = "only_errors", defaultValue = "false") boolean onlyErrors,
      @RequestParam(name = "cursor", required = false) String cursor,
      @RequestParam(name = "limit", required = false) String limit) {
    Page page = imports.rows(id, onlyErrors, cursor, limit);
    return new RowsResponse(
        page.rows().stream().map(RowResponse::of).toList(),
        page.next() == null ? null : page.next().toString());
  }

  @PostMapping("/v1/imports/{id}/confirm")
  JobResponse confirm(
      @AuthenticationPrincipal CurrentUser actor,
      @PathVariable String id,
      @RequestHeader(name = "Idempotency-Key", required = false) String idempotencyKey) {
    return JobResponse.of(imports.confirm(actor, id, idempotencyKey));
  }

  @GetMapping("/v1/import-templates/{importType}")
  ResponseEntity<String> template(@PathVariable String importType) {
    String csv = imports.template(importType);
    return ResponseEntity.ok()
        .contentType(new MediaType("text", "csv", StandardCharsets.UTF_8))
        .cacheControl(CacheControl.noStore())
        .header(
            HttpHeaders.CONTENT_DISPOSITION,
            ContentDisposition.attachment()
                .filename(ImportTexts.text("template." + importType))
                .build()
                .toString())
        .body(csv);
  }

  static String fileName(String sent) {
    if (sent == null || sent.indexOf('%') < 0) {
      return sent;
    }
    try {
      String decoded = UriUtils.decode(sent, StandardCharsets.UTF_8);
      return decoded
              .codePoints()
              .anyMatch(c -> Character.isISOControl(c) || Character.getType(c) == Character.FORMAT)
          ? sent
          : decoded;
    } catch (IllegalArgumentException notEncoded) {
      return sent;
    }
  }
}
