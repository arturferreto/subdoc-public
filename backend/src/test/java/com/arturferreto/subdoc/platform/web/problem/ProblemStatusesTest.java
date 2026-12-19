package com.arturferreto.subdoc.platform.web.problem;

import static org.assertj.core.api.Assertions.assertThat;

import com.arturferreto.subdoc.shared.domain.ProblemCode;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class ProblemStatusesTest {

  @Test
  void mapsCodesToTheStatusesOfTheErrorCatalog() {
    assertThat(ProblemStatuses.of(ProblemCode.VALIDATION_ERROR)).isEqualTo(HttpStatus.BAD_REQUEST);
    assertThat(ProblemStatuses.of(ProblemCode.USER_INACTIVE)).isEqualTo(HttpStatus.FORBIDDEN);
    assertThat(ProblemStatuses.of(ProblemCode.SCHEDULE_CONFLICT)).isEqualTo(HttpStatus.CONFLICT);
    assertThat(ProblemStatuses.of(ProblemCode.VERSION_MISMATCH))
        .isEqualTo(HttpStatus.PRECONDITION_FAILED);
    assertThat(ProblemStatuses.of(ProblemCode.WITHDRAWAL_DEADLINE_PASSED).value()).isEqualTo(422);
    assertThat(ProblemStatuses.of(ProblemCode.APP_VERSION_UNSUPPORTED).value()).isEqualTo(426);
    assertThat(ProblemStatuses.of(ProblemCode.PRECONDITION_REQUIRED).value()).isEqualTo(428);
  }

  @Test
  void mapsFrameworkStatusesToACode() {
    assertThat(ProblemStatuses.codeFor(401)).isEqualTo(ProblemCode.UNAUTHENTICATED);
    assertThat(ProblemStatuses.codeFor(404)).isEqualTo(ProblemCode.NOT_FOUND);
    assertThat(ProblemStatuses.codeFor(405)).isEqualTo(ProblemCode.NOT_FOUND);
    assertThat(ProblemStatuses.codeFor(415)).isEqualTo(ProblemCode.VALIDATION_ERROR);
    assertThat(ProblemStatuses.codeFor(503)).isEqualTo(ProblemCode.SERVICE_UNAVAILABLE);
    assertThat(ProblemStatuses.codeFor(502)).isEqualTo(ProblemCode.INTERNAL_ERROR);
  }

  @Test
  void everyCodeMapsBackToItsOwnStatusFamily() {
    for (ProblemCode code : ProblemCode.values()) {
      assertThat(ProblemStatuses.of(code).isError()).as(code.name()).isTrue();
    }
  }
}
