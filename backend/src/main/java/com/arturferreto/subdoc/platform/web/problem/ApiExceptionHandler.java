package com.arturferreto.subdoc.platform.web.problem;

import com.arturferreto.subdoc.importing.domain.ImportTexts;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.NativeWebRequest;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(ApiExceptionHandler.class);

  private static final Set<Integer> BUSINESS_STATUSES = Set.of(409, 422);

  private final Problems problems;

  public ApiExceptionHandler(Problems problems) {
    this.problems = problems;
  }

  @ExceptionHandler(DomainException.class)
  ResponseEntity<Object> handleDomain(DomainException ex, HttpServletRequest request) {
    ProblemDetail problem = problems.create(ex.code(), ex.getMessage(), ex.violations(), request);
    ex.extensions().forEach(problem::setProperty);
    return respond(problem);
  }

  @ExceptionHandler(AuthenticationException.class)
  ResponseEntity<Object> handleAuthentication(
      AuthenticationException ex, HttpServletRequest request) {
    return respond(problems.create(ProblemCode.UNAUTHENTICATED, null, request));
  }

  @ExceptionHandler(AccessDeniedException.class)
  ResponseEntity<Object> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request) {
    return respond(problems.create(ProblemCode.FORBIDDEN, null, request));
  }

  @ExceptionHandler(Exception.class)
  ResponseEntity<Object> handleUnexpected(Exception ex, HttpServletRequest request) {
    log.error("Unhandled exception", ex);
    return respond(problems.create(ProblemCode.INTERNAL_ERROR, null, request));
  }

  @Override
  protected ResponseEntity<Object> handleMaxUploadSizeExceededException(
      MaxUploadSizeExceededException ex,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    return handleDomain(
        DomainException.invalid(
            "file", FieldErrorCode.MAX_LENGTH, ImportTexts.text("file.too-large")),
        ((NativeWebRequest) request).getNativeRequest(HttpServletRequest.class));
  }

  @Override
  protected ResponseEntity<Object> handleHttpMessageNotReadable(
      HttpMessageNotReadableException ex,
      HttpHeaders headers,
      HttpStatusCode status,
      WebRequest request) {
    for (Throwable cause = ex.getCause(); cause != null; cause = cause.getCause()) {
      if (cause instanceof DomainException domain) {
        return handleDomain(
            domain, ((NativeWebRequest) request).getNativeRequest(HttpServletRequest.class));
      }
    }
    return super.handleHttpMessageNotReadable(ex, headers, status, request);
  }

  @Override
  protected ResponseEntity<Object> handleExceptionInternal(
      Exception ex,
      Object body,
      HttpHeaders headers,
      HttpStatusCode statusCode,
      WebRequest request) {
    HttpServletRequest servletRequest =
        ((NativeWebRequest) request).getNativeRequest(HttpServletRequest.class);
    ProblemDetail problem =
        body instanceof ProblemDetail detail ? detail : ProblemDetail.forStatus(statusCode);
    if (statusCode.is5xxServerError()) {
      log.error("Request failed with status {}", statusCode.value(), ex);
    }
    ProblemCode code = ProblemStatuses.codeFor(statusCode.value());
    HttpStatus status = ProblemStatuses.of(code);
    if (BUSINESS_STATUSES.contains(statusCode.value())) {
      log.warn(
          "Status {} raised without a DomainException was answered as {} {}",
          statusCode.value(),
          status.value(),
          code,
          ex);
    }
    String detail = status.is4xxClientError() ? problem.getDetail() : null;
    problem.setStatus(status);
    List<FieldViolation> violations =
        ex instanceof HttpMessageNotReadableException unreadable
            ? BodyViolations.of(unreadable)
            : List.of();
    problems.complete(problem, code, detail, violations, servletRequest);
    HttpHeaders responseHeaders = new HttpHeaders();
    responseHeaders.putAll(headers);
    if (status.value() != statusCode.value()) {
      responseHeaders.remove(HttpHeaders.ALLOW);
    }
    return ResponseEntity.status(status)
        .headers(responseHeaders)
        .contentType(MediaType.APPLICATION_PROBLEM_JSON)
        .body(problem);
  }

  private static ResponseEntity<Object> respond(ProblemDetail problem) {
    return ResponseEntity.status(problem.getStatus())
        .contentType(MediaType.APPLICATION_PROBLEM_JSON)
        .body(problem);
  }
}
