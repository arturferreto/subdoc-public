package com.arturferreto.subdoc.platform.logging;

import static org.assertj.core.api.Assertions.assertThat;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.LoggerContext;
import ch.qos.logback.classic.spi.LoggingEvent;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

class CloudLoggingFormatterTest {

  private final CloudLoggingFormatter formatter = new CloudLoggingFormatter("demo-subdoc");

  @Test
  void writesOneJsonLineWithSeverityMessageAndTraceId() {
    LoggingEvent event =
        event(Level.WARN, "slow read", Map.of("trace_id", "4bf92f3577b34da6a3ce929d0e0e4736"));

    String line = formatter.format(event);

    assertThat(line)
        .endsWith("\n")
        .contains("\"severity\":\"WARNING\"")
        .contains("\"message\":\"slow read\"")
        .contains("\"trace_id\":\"4bf92f3577b34da6a3ce929d0e0e4736\"")
        .contains(
            "\"logging.googleapis.com/trace\":"
                + "\"projects/demo-subdoc/traces/4bf92f3577b34da6a3ce929d0e0e4736\"")
        .doesNotContain("stack_trace")
        .doesNotContain("user_id");
  }

  @Test
  void includesTheAuthenticatedUserId() {
    LoggingEvent event =
        event(
            Level.INFO,
            "session started",
            Map.of("trace_id", "4bf92f3577b34da6a3ce929d0e0e4736", "user_id", "u1"));

    assertThat(formatter.format(event)).contains("\"user_id\":\"u1\"");
  }

  @Test
  void omitsTheCloudTraceFieldWithoutAProjectId() {
    LoggingEvent event =
        event(Level.INFO, "hello", Map.of("trace_id", "4bf92f3577b34da6a3ce929d0e0e4736"));

    assertThat(new CloudLoggingFormatter((String) null).format(event))
        .contains("\"trace_id\"")
        .doesNotContain("logging.googleapis.com/trace");
  }

  @Test
  void readsTheProjectIdFromTheEnvironment() {
    MockEnvironment environment =
        new MockEnvironment().withProperty("app.firebase.project-id", "subdoc-dev");
    LoggingEvent event =
        event(Level.INFO, "hello", Map.of("trace_id", "4bf92f3577b34da6a3ce929d0e0e4736"));

    assertThat(new CloudLoggingFormatter(environment).format(event))
        .contains("projects/subdoc-dev/traces/4bf92f3577b34da6a3ce929d0e0e4736");
  }

  @Test
  void includesTheStackTraceOfErrors() {
    LoggingEvent event = event(Level.ERROR, "boom", Map.of());
    event.setThrowableProxy(
        new ch.qos.logback.classic.spi.ThrowableProxy(new IllegalStateException("broken")));

    assertThat(formatter.format(event))
        .contains("\"severity\":\"ERROR\"")
        .contains("IllegalStateException: broken")
        .doesNotContain("trace_id")
        .doesNotContain("logging.googleapis.com/trace");
  }

  @Test
  void mapsLogbackLevelsToCloudLoggingSeverities() {
    assertThat(CloudLoggingFormatter.severity(Level.INFO)).isEqualTo("INFO");
    assertThat(CloudLoggingFormatter.severity(Level.DEBUG)).isEqualTo("DEBUG");
    assertThat(CloudLoggingFormatter.severity(Level.TRACE)).isEqualTo("DEBUG");
  }

  private static LoggingEvent event(Level level, String message, Map<String, String> mdc) {
    LoggerContext context = new LoggerContext();
    LoggingEvent event = new LoggingEvent();
    event.setLoggerContext(context);
    event.setLoggerName("test");
    event.setLevel(level);
    event.setMessage(message);
    event.setThreadName("main");
    event.setTimeStamp(0);
    event.setMDCPropertyMap(mdc);
    return event;
  }
}
