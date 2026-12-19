package com.arturferreto.subdoc.platform.health;

import java.time.Instant;

public record HealthResponse(Status status, String version, Instant time, Status firestore) {

  public enum Status {
    UP,
    DOWN
  }
}
