package com.arturferreto.subdoc.platform.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class TraceIdsTest {

  private static final String TRACE_ID = "4bf92f3577b34da6a3ce929d0e0e4736";

  @Test
  void readsTheTraceIdFromTraceparent() {
    assertThat(TraceIds.resolve("00-" + TRACE_ID + "-00f067aa0ba902b7-01", null))
        .isEqualTo(TRACE_ID);
  }

  @Test
  void fallsBackToTheCloudTraceContextHeader() {
    assertThat(TraceIds.resolve(null, TRACE_ID.toUpperCase() + "/1;o=1")).isEqualTo(TRACE_ID);
  }

  @Test
  void prefersTraceparentOverCloudTraceContext() {
    String other = "105445aa7843bc8bf206b12000100000";

    assertThat(TraceIds.resolve("00-" + TRACE_ID + "-00f067aa0ba902b7-01", other + "/1"))
        .isEqualTo(TRACE_ID);
  }

  @Test
  void generatesAnIdWhenHeadersAreMissingOrInvalid() {
    assertThat(TraceIds.resolve(null, null)).matches("[0-9a-f]{32}");
    assertThat(TraceIds.resolve("garbage", "not-a-trace/1")).matches("[0-9a-f]{32}");
    assertThat(TraceIds.resolve("00-" + "0".repeat(32) + "-00f067aa0ba902b7-01", null))
        .isNotEqualTo("0".repeat(32));
  }
}
