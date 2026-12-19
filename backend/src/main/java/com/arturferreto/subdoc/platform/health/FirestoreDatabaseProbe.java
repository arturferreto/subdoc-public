package com.arturferreto.subdoc.platform.health;

import com.google.cloud.firestore.Firestore;
import java.time.Duration;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class FirestoreDatabaseProbe implements DatabaseProbe {

  static final String COLLECTION = "system";
  static final String DOCUMENT = "health";

  private static final Logger log = LoggerFactory.getLogger(FirestoreDatabaseProbe.class);

  private final Firestore firestore;
  private final Duration timeout;

  FirestoreDatabaseProbe(
      Firestore firestore, @Value("${app.health.firestore-timeout}") Duration timeout) {
    this.firestore = firestore;
    this.timeout = timeout;
  }

  @Override
  public boolean isAvailable() {
    try {
      firestore
          .collection(COLLECTION)
          .document(DOCUMENT)
          .get()
          .get(timeout.toMillis(), TimeUnit.MILLISECONDS);
      return true;
    } catch (InterruptedException ex) {
      Thread.currentThread().interrupt();
      return false;
    } catch (ExecutionException | TimeoutException | RuntimeException ex) {
      log.warn("Firestore health read failed: {}", ex.toString());
      return false;
    }
  }
}
