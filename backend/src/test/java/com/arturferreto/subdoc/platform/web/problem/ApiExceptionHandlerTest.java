package com.arturferreto.subdoc.platform.web.problem;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.arturferreto.subdoc.platform.web.TraceIds;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import java.net.URI;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.context.request.ServletWebRequest;
import org.springframework.web.server.ResponseStatusException;

class ApiExceptionHandlerTest {

  private static final String TRACE_ID = "4bf92f3577b34da6a3ce929d0e0e4736";

  private final ResourceBundleMessageSource messages = messageSource();
  private final ApiExceptionHandler handler = new ApiExceptionHandler(new Problems(messages));
  private final MockHttpServletRequest request = request();

  @Test
  void domainExceptionUsesTheStatusTypeAndTitleOfItsCode() {
    ResponseEntity<Object> response =
        handler.handleDomain(
            new DomainException(ProblemCode.DATE_IN_PAST, "date is in the past"), request);

    ProblemDetail problem = problem(response);
    assertThat(response.getStatusCode().value()).isEqualTo(422);
    assertThat(response.getHeaders().getContentType())
        .isEqualTo(MediaType.APPLICATION_PROBLEM_JSON);
    assertThat(problem.getStatus()).isEqualTo(422);
    assertThat(problem.getType()).isEqualTo(URI.create("urn:subdoc:problem:date-in-past"));
    assertThat(problem.getTitle()).isEqualTo("Data anterior a hoje");
    assertThat(problem.getInstance()).isEqualTo(URI.create("/v1/substitutions"));
    assertThat(problem.getProperties())
        .containsEntry("code", "DATE_IN_PAST")
        .containsEntry("trace_id", TRACE_ID);
  }

  @Test
  void unexpectedExceptionIsA500WithoutDetailOrStackTrace() {
    ResponseEntity<Object> response =
        handler.handleUnexpected(
            new IllegalStateException("database password is hunter2"), request);

    ProblemDetail problem = problem(response);
    assertThat(response.getStatusCode().value()).isEqualTo(500);
    assertThat(problem.getDetail()).isNull();
    assertThat(problem.getProperties())
        .containsEntry("code", "INTERNAL_ERROR")
        .containsOnlyKeys("code", "trace_id");
    assertThat(problem.toString())
        .doesNotContain("hunter2")
        .doesNotContain("IllegalStateException");
  }

  @Test
  void authenticationFailureIsUnauthenticated() {
    ResponseEntity<Object> response =
        handler.handleAuthentication(new InsufficientAuthenticationException("no token"), request);

    assertThat(response.getStatusCode().value()).isEqualTo(401);
    assertThat(problem(response).getProperties()).containsEntry("code", "UNAUTHENTICATED");
  }

  @Test
  void methodNotAllowedIsAnsweredAsNotFound() throws Exception {
    ResponseEntity<Object> response =
        handler.handleException(
            new HttpRequestMethodNotSupportedException("PUT", List.of("GET")),
            new ServletWebRequest(request));

    ProblemDetail problem = problem(response);
    assertThat(response.getStatusCode().value()).isEqualTo(404);
    assertThat(response.getHeaders().containsHeader(HttpHeaders.ALLOW)).isFalse();
    assertThat(problem.getStatus()).isEqualTo(404);
    assertThat(problem.getProperties()).containsEntry("code", "NOT_FOUND");
  }

  @Test
  void bareConflictWithoutDomainExceptionIsAValidationErrorAndIsLogged() throws Exception {
    ListAppender<ILoggingEvent> appender = new ListAppender<>();
    Logger logger = (Logger) LoggerFactory.getLogger(ApiExceptionHandler.class);
    appender.start();
    logger.addAppender(appender);
    try {
      ResponseEntity<Object> response =
          handler.handleException(
              new ResponseStatusException(HttpStatus.CONFLICT), new ServletWebRequest(request));

      assertThat(response.getStatusCode().value()).isEqualTo(400);
      assertThat(problem(response).getProperties()).containsEntry("code", "VALIDATION_ERROR");
      assertThat(appender.list)
          .singleElement()
          .satisfies(
              event -> {
                assertThat(event.getLevel()).isEqualTo(Level.WARN);
                assertThat(event.getFormattedMessage())
                    .contains("409 raised without a DomainException");
              });
    } finally {
      logger.detachAppender(appender);
    }
  }

  @Test
  void unsupportedMediaTypeIsAValidationError() throws Exception {
    ResponseEntity<Object> response =
        handler.handleException(
            new HttpMediaTypeNotSupportedException(
                MediaType.TEXT_PLAIN, List.of(MediaType.APPLICATION_JSON), HttpMethod.POST),
            new ServletWebRequest(request));

    ProblemDetail problem = problem(response);
    assertThat(response.getStatusCode().value()).isEqualTo(400);
    assertThat(problem.getProperties())
        .containsEntry("code", "VALIDATION_ERROR")
        .containsEntry("trace_id", TRACE_ID);
    assertThat(problem.getType()).isEqualTo(URI.create("urn:subdoc:problem:validation-error"));
  }

  @Test
  void fieldViolationsBecomeTheErrorsArray() {
    ResponseEntity<Object> response =
        handler.handleDomain(
            DomainException.invalid("email", FieldErrorCode.INVALID_EMAIL_DOMAIN, "bad domain"),
            request);

    ProblemDetail problem = problem(response);
    assertThat(response.getStatusCode().value()).isEqualTo(400);
    assertThat(problem.getProperties())
        .containsEntry("code", "VALIDATION_ERROR")
        .containsEntry(
            "errors",
            List.of(
                new FieldViolation("email", FieldErrorCode.INVALID_EMAIL_DOMAIN, "bad domain")));
  }

  @Test
  void everyValidationErrorHasAnErrorsArray() throws Exception {
    ResponseEntity<Object> response =
        handler.handleException(
            new HttpMediaTypeNotSupportedException(
                MediaType.TEXT_PLAIN, List.of(MediaType.APPLICATION_JSON), HttpMethod.POST),
            new ServletWebRequest(request));

    assertThat(problem(response).getProperties()).containsEntry("errors", List.of());
  }

  @Test
  void otherProblemsHaveNoErrorsArray() {
    ResponseEntity<Object> response =
        handler.handleDomain(new DomainException(ProblemCode.LAST_ADMIN, "last admin"), request);

    assertThat(problem(response).getProperties()).doesNotContainKey("errors");
  }

  @Test
  void anUnreadableBodyIsAFormatErrorOnTheBody() throws Exception {
    ResponseEntity<Object> response =
        handler.handleException(
            new HttpMessageNotReadableException(
                "JSON parse error", new MockHttpInputMessage(new byte[0])),
            new ServletWebRequest(request));

    assertThat(response.getStatusCode().value()).isEqualTo(400);
    assertThat(problem(response).getProperties())
        .containsEntry(
            "errors",
            List.of(
                new FieldViolation(
                    "body", FieldErrorCode.INVALID_FORMAT, "The body is not valid JSON")));
  }

  @Test
  void everyProblemCodeHasAPortugueseTitle() {
    for (ProblemCode code : ProblemCode.values()) {
      String title =
          messages.getMessage(
              "problem." + code.name() + ".title", null, null, Problems.USER_LOCALE);
      assertThat(title).as(code.name()).isNotBlank().isNotEqualTo(code.name());
    }
  }

  private static ProblemDetail problem(ResponseEntity<Object> response) {
    assertThat(response.getBody()).isInstanceOf(ProblemDetail.class);
    return (ProblemDetail) response.getBody();
  }

  private static ResourceBundleMessageSource messageSource() {
    ResourceBundleMessageSource source = new ResourceBundleMessageSource();
    source.setBasename("i18n/messages");
    source.setDefaultEncoding("UTF-8");
    source.setFallbackToSystemLocale(false);
    return source;
  }

  private static MockHttpServletRequest request() {
    MockHttpServletRequest request = new MockHttpServletRequest("POST", "/v1/substitutions");
    request.setAttribute(TraceIds.ATTRIBUTE, TRACE_ID);
    return request;
  }
}
