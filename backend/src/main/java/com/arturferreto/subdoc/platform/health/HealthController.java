package com.arturferreto.subdoc.platform.health;

import com.arturferreto.subdoc.platform.health.HealthResponse.Status;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.info.BuildProperties;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class HealthController {

  private final DatabaseProbe database;
  private final Clock clock;
  private final String version;

  HealthController(
      DatabaseProbe database,
      Clock clock,
      ObjectProvider<BuildProperties> buildProperties,
      @Value("${app.health.cache-ttl}") Duration cacheTtl) {
    this.database = new CachedDatabaseProbe(database, clock, cacheTtl);
    this.clock = clock;
    BuildProperties build = buildProperties.getIfAvailable();
    this.version = build != null ? build.getVersion() : "unknown";
  }

  @GetMapping("/v1/health")
  ResponseEntity<HealthResponse> health() {
    Status firestore = database.isAvailable() ? Status.UP : Status.DOWN;
    HttpStatus httpStatus = firestore == Status.UP ? HttpStatus.OK : HttpStatus.SERVICE_UNAVAILABLE;
    Instant now = Instant.now(clock).truncatedTo(ChronoUnit.SECONDS);
    return ResponseEntity.status(httpStatus)
        .cacheControl(CacheControl.noStore())
        .body(new HealthResponse(firestore, version, now, firestore));
  }
}
