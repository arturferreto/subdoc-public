package com.arturferreto.subdoc.platform.web;

import jakarta.servlet.http.HttpServletRequest;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

public final class TraceIds {

  public static final String ATTRIBUTE = TraceIds.class.getName() + ".traceId";

  public static final String MDC_KEY = "trace_id";

  private static final Pattern TRACE_ID = Pattern.compile("[0-9a-f]{32}");
  private static final String ZERO_TRACE_ID = "0".repeat(32);

  private TraceIds() {}

  public static String resolve(String traceparent, String cloudTraceContext) {
    String fromTraceparent = fromTraceparent(traceparent);
    if (fromTraceparent != null) {
      return fromTraceparent;
    }
    String fromCloudTrace = fromCloudTraceContext(cloudTraceContext);
    if (fromCloudTrace != null) {
      return fromCloudTrace;
    }
    return UUID.randomUUID().toString().replace("-", "");
  }

  public static String of(HttpServletRequest request) {
    Object traceId = request.getAttribute(ATTRIBUTE);
    return traceId instanceof String value ? value : resolve(null, null);
  }

  private static String fromTraceparent(String header) {
    if (header == null) {
      return null;
    }
    String[] parts = header.trim().split("-");
    return parts.length >= 4 ? validOrNull(parts[1]) : null;
  }

  private static String fromCloudTraceContext(String header) {
    if (header == null) {
      return null;
    }
    int slash = header.indexOf('/');
    return validOrNull(slash < 0 ? header.trim() : header.substring(0, slash).trim());
  }

  private static String validOrNull(String candidate) {
    String traceId = candidate.toLowerCase(Locale.ROOT);
    return TRACE_ID.matcher(traceId).matches() && !traceId.equals(ZERO_TRACE_ID) ? traceId : null;
  }
}
