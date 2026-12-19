package com.arturferreto.subdoc.platform.web.problem;

import com.arturferreto.subdoc.shared.domain.ProblemCode;
import org.springframework.http.HttpStatus;

final class ProblemStatuses {

  private ProblemStatuses() {}

  static HttpStatus of(ProblemCode code) {
    return switch (code) {
      case VALIDATION_ERROR -> HttpStatus.BAD_REQUEST;
      case UNAUTHENTICATED -> HttpStatus.UNAUTHORIZED;
      case EMAIL_DOMAIN_NOT_ALLOWED,
          USER_NOT_AUTHORIZED,
          USER_INACTIVE,
          FORBIDDEN,
          FORBIDDEN_REQUESTER,
          JUSTIFICATION_OWNER_ONLY,
          SUBSTITUTION_COMPLETED,
          NOT_DESIGNATED_SUBSTITUTE ->
          HttpStatus.FORBIDDEN;
      case NOT_FOUND -> HttpStatus.NOT_FOUND;
      case SCHEDULE_CONFLICT,
          INVALID_STATUS_TRANSITION,
          LAST_ADMIN,
          EMAIL_ALREADY_AUTHORIZED,
          ACCOUNT_LINK_CONFLICT,
          DUPLICATE_RESOURCE,
          INACTIVE_REFERENCE,
          TEACHING_SCHEDULE_CONFLICT,
          ACADEMIC_TERM_CONFLICT,
          IMPORT_HAS_ERRORS,
          DEPENDENT_SUBSTITUTION_EXISTS ->
          HttpStatus.CONFLICT;
      case VERSION_MISMATCH -> HttpStatus.PRECONDITION_FAILED;
      case PAYLOAD_TOO_LARGE -> HttpStatus.CONTENT_TOO_LARGE;
      case IDEMPOTENCY_KEY_REUSED,
          DATE_IN_PAST,
          NON_SCHOOL_DAY,
          LESSON_NOT_IN_REQUESTER_SCHEDULE,
          REQUESTER_NOT_ELIGIBLE,
          SUBSTITUTE_NOT_ELIGIBLE,
          SWAP_RULE_VIOLATION,
          ACADEMIC_TERM_NOT_CONFIGURED,
          WITHDRAWAL_DEADLINE_PASSED ->
          HttpStatus.UNPROCESSABLE_CONTENT;
      case APP_VERSION_UNSUPPORTED -> HttpStatus.UPGRADE_REQUIRED;
      case PRECONDITION_REQUIRED -> HttpStatus.PRECONDITION_REQUIRED;
      case RATE_LIMITED -> HttpStatus.TOO_MANY_REQUESTS;
      case INTERNAL_ERROR -> HttpStatus.INTERNAL_SERVER_ERROR;
      case SERVICE_UNAVAILABLE -> HttpStatus.SERVICE_UNAVAILABLE;
    };
  }

  static ProblemCode codeFor(int status) {
    return switch (status) {
      case 401 -> ProblemCode.UNAUTHENTICATED;
      case 403 -> ProblemCode.FORBIDDEN;
      case 404, 405 -> ProblemCode.NOT_FOUND;
      case 413 -> ProblemCode.PAYLOAD_TOO_LARGE;
      case 428 -> ProblemCode.PRECONDITION_REQUIRED;
      case 429 -> ProblemCode.RATE_LIMITED;
      case 503 -> ProblemCode.SERVICE_UNAVAILABLE;
      default -> status >= 500 ? ProblemCode.INTERNAL_ERROR : ProblemCode.VALIDATION_ERROR;
    };
  }
}
