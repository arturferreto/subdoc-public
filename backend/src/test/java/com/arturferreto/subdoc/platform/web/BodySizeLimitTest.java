package com.arturferreto.subdoc.platform.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import jakarta.servlet.FilterChain;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class BodySizeLimitTest {

  private final List<Exception> refused = new ArrayList<>();
  private final BodySizeLimit limit =
      new BodySizeLimit(
          (request, response, handler, e) -> {
            refused.add(e);
            return null;
          });
  private final List<Integer> read = new ArrayList<>();
  private final FilterChain chain =
      (request, response) -> read.add(request.getInputStream().readAllBytes().length);

  @Test
  void aDeclaredBodyOverOneMegabyteIsRefusedBeforeTheChain() throws Exception {
    limit.doFilter(declared(BodySizeLimit.MAX_BYTES), new MockHttpServletResponse(), chain);
    limit.doFilter(declared(BodySizeLimit.MAX_BYTES + 1), new MockHttpServletResponse(), chain);

    assertThat(read).containsExactly(BodySizeLimit.MAX_BYTES);
    assertThat(refused).singleElement().satisfies(BodySizeLimitTest::isMaxLengthOnBody);
  }

  @Test
  void aBodyWithoutALengthIsRefusedAtTheBytePastOneMegabyte() throws Exception {
    limit.doFilter(chunked(BodySizeLimit.MAX_BYTES), new MockHttpServletResponse(), chain);
    assertThat(read).containsExactly(BodySizeLimit.MAX_BYTES);

    assertThatThrownBy(
            () ->
                limit.doFilter(
                    chunked(BodySizeLimit.MAX_BYTES + 1), new MockHttpServletResponse(), chain))
        .satisfies(BodySizeLimitTest::isMaxLengthOnBody);
  }

  @Test
  void theImportUploadKeepsItsOwnLimit() throws Exception {
    MockHttpServletRequest upload = declared(BodySizeLimit.MAX_BYTES + 1);
    upload.setRequestURI("/v1/imports");

    limit.doFilter(upload, new MockHttpServletResponse(), chain);

    assertThat(refused).isEmpty();
    assertThat(read).containsExactly(BodySizeLimit.MAX_BYTES + 1);
  }

  private static MockHttpServletRequest declared(int bytes) {
    MockHttpServletRequest request = new MockHttpServletRequest("POST", "/v1/courses");
    request.setContent(new byte[bytes]);
    return request;
  }

  private static MockHttpServletRequest chunked(int bytes) {
    MockHttpServletRequest request =
        new MockHttpServletRequest("POST", "/v1/courses") {
          @Override
          public long getContentLengthLong() {
            return -1;
          }
        };
    request.setContent(new byte[bytes]);
    return request;
  }

  private static void isMaxLengthOnBody(Throwable e) {
    assertThat(e).isInstanceOf(DomainException.class);
    assertThat(((DomainException) e).violations())
        .singleElement()
        .satisfies(
            v -> {
              assertThat(v.field()).isEqualTo("body");
              assertThat(v.code()).isEqualTo(FieldErrorCode.MAX_LENGTH);
            });
  }
}
