package com.arturferreto.subdoc.platform.logging;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.classic.spi.IThrowableProxy;
import ch.qos.logback.classic.spi.ThrowableProxyUtil;
import com.arturferreto.subdoc.platform.web.TraceIds;
import java.time.Instant;
import org.springframework.boot.json.JsonWriter;
import org.springframework.boot.logging.structured.StructuredLogFormatter;
import org.springframework.core.env.Environment;

public class CloudLoggingFormatter implements StructuredLogFormatter<ILoggingEvent> {

  public static final String USER_ID_MDC_KEY = "user_id";

  private static final String TRACE_FIELD = "logging.googleapis.com/trace";

  private final JsonWriter<ILoggingEvent> writer;

  public CloudLoggingFormatter(Environment environment) {
    this(environment.getProperty("app.firebase.project-id"));
  }

  CloudLoggingFormatter(String projectId) {
    String tracePrefix =
        projectId == null || projectId.isBlank() ? null : "projects/" + projectId + "/traces/";
    this.writer =
        JsonWriter.<ILoggingEvent>of(
                members -> {
                  members.add(
                      "time", event -> Instant.ofEpochMilli(event.getTimeStamp()).toString());
                  members.add("severity", event -> severity(event.getLevel()));
                  members.add("message", ILoggingEvent::getFormattedMessage);
                  members.add("logger", ILoggingEvent::getLoggerName);
                  members.add("thread", ILoggingEvent::getThreadName);
                  members.add("trace_id", CloudLoggingFormatter::traceId).whenNotNull();
                  members
                      .add("user_id", event -> event.getMDCPropertyMap().get(USER_ID_MDC_KEY))
                      .whenNotNull();
                  members.add(TRACE_FIELD, event -> trace(tracePrefix, event)).whenNotNull();
                  members
                      .add("stack_trace", ILoggingEvent::getThrowableProxy)
                      .whenNotNull()
                      .as(CloudLoggingFormatter::stackTrace);
                })
            .withNewLineAtEnd();
  }

  @Override
  public String format(ILoggingEvent event) {
    return writer.writeToString(event);
  }

  static String severity(Level level) {
    return switch (level.toInt()) {
      case Level.ERROR_INT -> "ERROR";
      case Level.WARN_INT -> "WARNING";
      case Level.INFO_INT -> "INFO";
      default -> "DEBUG";
    };
  }

  private static String traceId(ILoggingEvent event) {
    return event.getMDCPropertyMap().get(TraceIds.MDC_KEY);
  }

  private static String trace(String tracePrefix, ILoggingEvent event) {
    String traceId = traceId(event);
    return tracePrefix == null || traceId == null ? null : tracePrefix + traceId;
  }

  private static String stackTrace(IThrowableProxy throwable) {
    return ThrowableProxyUtil.asString(throwable);
  }
}
