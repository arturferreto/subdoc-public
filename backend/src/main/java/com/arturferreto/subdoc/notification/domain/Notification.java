package com.arturferreto.subdoc.notification.domain;

import com.arturferreto.subdoc.identity.domain.UserId;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.time.ZoneId;
import java.util.Collection;
import java.util.Objects;
import java.util.UUID;
import java.util.stream.Collectors;

public record Notification(
    String id,
    UserId userId,
    String substitutionId,
    NotificationType type,
    String title,
    String message,
    Instant createdAt,
    Instant expiresAt,
    Delivery delivery,
    String achievementCode,
    String leaveId) {

  static final Period RETENTION = Period.ofMonths(12);

  public Notification {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(userId, "userId");
    Objects.requireNonNull(substitutionId, "substitutionId");
    Objects.requireNonNull(type, "type");
    Objects.requireNonNull(title, "title");
    Objects.requireNonNull(message, "message");
    Objects.requireNonNull(createdAt, "createdAt");
    Objects.requireNonNull(expiresAt, "expiresAt");
    Objects.requireNonNull(delivery, "delivery");
  }

  public static Notification of(
      UserId to,
      String substitutionId,
      NotificationType type,
      String title,
      String message,
      Instant now,
      ZoneId zone) {
    return new Notification(
        UUID.randomUUID().toString(),
        to,
        substitutionId,
        type,
        title,
        message,
        now,
        now.atZone(zone).plus(RETENTION).toInstant(),
        Delivery.pending(now),
        null,
        null);
  }

  public static String startingSoonId(String substitutionId, LocalDate day, UserId to) {
    return UUID.nameUUIDFromBytes(
            ("STARTING_SOON|" + substitutionId + "|" + day + "|" + to.value())
                .getBytes(StandardCharsets.UTF_8))
        .toString();
  }

  public static String reminderId(String substitutionId, LocalDate day, UserId to) {
    return UUID.nameUUIDFromBytes(
            ("DAILY_REMINDER|" + substitutionId + "|" + day + "|" + to.value())
                .getBytes(StandardCharsets.UTF_8))
        .toString();
  }

  public static String achievementId(UserId to, String firstCode) {
    return UUID.nameUUIDFromBytes(
            ("ACHIEVEMENT|" + to.value() + "|" + firstCode).getBytes(StandardCharsets.UTF_8))
        .toString();
  }

  public static String leaveNoticeId(
      NotificationType type, String leaveId, UserId to, Collection<String> substitutionIds) {
    return UUID.nameUUIDFromBytes(
            ("LEAVE|"
                    + type
                    + "|"
                    + leaveId
                    + "|"
                    + to.value()
                    + "|"
                    + substitutionIds.stream().sorted().collect(Collectors.joining(",")))
                .getBytes(StandardCharsets.UTF_8))
        .toString();
  }

  public Notification inLeave(String leave) {
    return new Notification(
        id,
        userId,
        substitutionId,
        type,
        title,
        message,
        createdAt,
        expiresAt,
        delivery,
        achievementCode,
        leave);
  }

  public Notification withId(String next) {
    return new Notification(
        next,
        userId,
        substitutionId,
        type,
        title,
        message,
        createdAt,
        expiresAt,
        delivery,
        achievementCode,
        leaveId);
  }

  public Notification with(Delivery next) {
    return new Notification(
        id,
        userId,
        substitutionId,
        type,
        title,
        message,
        createdAt,
        expiresAt,
        next,
        achievementCode,
        leaveId);
  }

  public Notification withAchievementCode(String code) {
    return new Notification(
        id,
        userId,
        substitutionId,
        type,
        title,
        message,
        createdAt,
        expiresAt,
        delivery,
        code,
        leaveId);
  }
}
