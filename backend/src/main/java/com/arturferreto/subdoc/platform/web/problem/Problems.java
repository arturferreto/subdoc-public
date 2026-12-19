package com.arturferreto.subdoc.platform.web.problem;

import com.arturferreto.subdoc.platform.web.TraceIds;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import jakarta.servlet.http.HttpServletRequest;
import java.net.URI;
import java.util.List;
import java.util.Locale;
import org.springframework.context.MessageSource;
import org.springframework.http.ProblemDetail;
import org.springframework.stereotype.Component;

@Component
public class Problems {

  static final Locale USER_LOCALE = Locale.forLanguageTag("pt-BR");

  private final MessageSource messages;

  Problems(MessageSource messages) {
    this.messages = messages;
  }

  public ProblemDetail create(ProblemCode code, String detail, HttpServletRequest request) {
    return create(code, detail, List.of(), request);
  }

  public ProblemDetail create(
      ProblemCode code,
      String detail,
      List<FieldViolation> violations,
      HttpServletRequest request) {
    ProblemDetail problem = ProblemDetail.forStatus(ProblemStatuses.of(code));
    return complete(problem, code, detail, violations, request);
  }

  ProblemDetail complete(
      ProblemDetail problem,
      ProblemCode code,
      String detail,
      List<FieldViolation> violations,
      HttpServletRequest request) {
    problem.setType(URI.create(code.type()));
    problem.setTitle(
        messages.getMessage("problem." + code.name() + ".title", null, code.name(), USER_LOCALE));
    problem.setDetail(detail);
    problem.setInstance(URI.create(request.getRequestURI()));
    problem.setProperty("code", code.name());
    problem.setProperty("trace_id", TraceIds.of(request));
    if (code == ProblemCode.VALIDATION_ERROR || !violations.isEmpty()) {
      problem.setProperty("errors", List.copyOf(violations));
    }
    return problem;
  }
}
