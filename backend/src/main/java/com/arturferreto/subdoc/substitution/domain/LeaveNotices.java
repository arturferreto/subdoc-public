package com.arturferreto.subdoc.substitution.domain;

import static com.arturferreto.subdoc.notification.domain.NotificationTexts.text;

import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.notification.domain.NotificationType;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;

public final class LeaveNotices {

  private static final Locale PT_BR = Locale.of("pt", "BR");

  public record Notice(
      UserId to,
      NotificationType type,
      String title,
      String message,
      List<SubstitutionSummary> lessons) {

    public Notice {
      Objects.requireNonNull(type, "type");
      lessons = List.copyOf(lessons);
    }
  }

  private LeaveNotices() {}

  public static List<Notice> created(
      LeaveRef leave, List<SubstitutionSummary> lessons, Person actor) {
    Person requester = lessons.getFirst().requester();
    Map<UserId, List<SubstitutionSummary>> bySubstitute = new LinkedHashMap<>();
    lessons.stream()
        .filter(s -> s.substitute() != null)
        .forEach(
            s -> bySubstitute.computeIfAbsent(s.substitute().id(), id -> new ArrayList<>()).add(s));
    List<Notice> notices = new ArrayList<>();
    bySubstitute.forEach(
        (substitute, theirs) ->
            notices.add(
                new Notice(
                    substitute,
                    NotificationType.SUBSTITUTE_REQUESTED,
                    text("LEAVE.requested", count(theirs.size())),
                    text("LEAVE.requested.message", requester.name(), days(theirs)),
                    theirs)));
    String period = text("period", dayMonth(leave.startDate()), dayMonth(leave.endDate()));
    if (!actor.id().equals(requester.id())) {
      notices.add(
          new Notice(
              requester.id(),
              NotificationType.SUBSTITUTION_CREATED_FOR_YOU,
              text("LEAVE.created_for_you"),
              text("LEAVE.created_for_you.message", actor.name(), period, count(lessons.size())),
              lessons));
    }
    long pending = lessons.stream().filter(s -> s.substitute() == null).count();
    notices.add(
        new Notice(
            null,
            pending > 0
                ? NotificationType.ADMIN_PENDING_SUBSTITUTE
                : NotificationType.ADMIN_NEW_SUBSTITUTION,
            text("LEAVE.admin", requester.name()),
            pending > 0
                ? text(
                    "LEAVE.admin.pending", period, count(lessons.size()), String.valueOf(pending))
                : text("LEAVE.admin.message", period, count(lessons.size())),
            lessons));
    return notices;
  }

  public static Notice accepted(LeaveRef leave, List<SubstitutionSummary> accepted, long waiting) {
    SubstitutionSummary first = accepted.getFirst();
    String period = text("period", dayMonth(leave.startDate()), dayMonth(leave.endDate()));
    return new Notice(
        first.requester().id(),
        NotificationType.SUBSTITUTE_ACCEPTED,
        text("LEAVE.accepted", first.substitute().name(), count(accepted.size())),
        waiting == 0
            ? text("LEAVE.accepted.message", period)
            : waiting == 1
                ? text("LEAVE.accepted.waiting.one", period)
                : text("LEAVE.accepted.waiting", period, String.valueOf(waiting)),
        accepted);
  }

  public record Cancelled(SubstitutionStatus before, SubstitutionSummary after) {}

  public static List<Notice> cancelled(LeaveRef leave, List<Cancelled> cancelled, Person actor) {
    List<SubstitutionSummary> lessons = cancelled.stream().map(Cancelled::after).toList();
    Person requester = lessons.getFirst().requester();
    String period = text("period", dayMonth(leave.startDate()), dayMonth(leave.endDate()));
    String title = text("LEAVE.cancelled");
    Map<UserId, List<SubstitutionSummary>> bySubstitute = new LinkedHashMap<>();
    lessons.stream()
        .filter(s -> s.substitute() != null)
        .forEach(
            s -> bySubstitute.computeIfAbsent(s.substitute().id(), id -> new ArrayList<>()).add(s));
    List<Notice> notices = new ArrayList<>();
    bySubstitute.forEach(
        (substitute, theirs) ->
            notices.add(
                new Notice(
                    substitute,
                    NotificationType.SUBSTITUTION_CANCELLED,
                    title,
                    text(
                        "LEAVE.cancelled.message",
                        actor.name(),
                        theirs.size() == 1
                            ? text("lessons.the.one")
                            : text("lessons.the", String.valueOf(theirs.size())),
                        span(theirs)),
                    theirs)));
    if (!actor.id().equals(requester.id())) {
      notices.add(
          new Notice(
              requester.id(),
              NotificationType.SUBSTITUTION_CANCELLED,
              title,
              text("LEAVE.cancelled.for_you", actor.name(), period, count(lessons.size())),
              lessons));
    }
    List<SubstitutionSummary> pending =
        cancelled.stream()
            .filter(c -> c.before() == SubstitutionStatus.PENDING_SUBSTITUTE)
            .map(Cancelled::after)
            .toList();
    if (!pending.isEmpty()) {
      notices.add(
          new Notice(
              null,
              NotificationType.SUBSTITUTION_CANCELLED,
              title,
              text("LEAVE.cancelled.admin", requester.name(), period, count(pending.size())),
              pending));
    }
    return notices;
  }

  private static String span(List<SubstitutionSummary> lessons) {
    List<LocalDate> days =
        lessons.stream().map(SubstitutionSummary::date).distinct().sorted().toList();
    return days.size() == 1
        ? text("LEAVE.on", dayMonth(days.getFirst()))
        : text("LEAVE.days.range", dayMonth(days.getFirst()), dayMonth(days.getLast()));
  }

  static String count(int lessons) {
    return lessons == 1 ? text("lessons.one") : text("lessons", String.valueOf(lessons));
  }

  static String days(List<SubstitutionSummary> lessons) {
    List<LocalDate> days =
        lessons.stream().map(SubstitutionSummary::date).distinct().sorted().toList();
    if (days.size() > 2) {
      return text("LEAVE.days.range", dayMonth(days.getFirst()), dayMonth(days.getLast()));
    }
    String first = day(days.getFirst());
    return days.size() == 1 ? first : text("list.and", first, day(days.get(1)).toLowerCase(PT_BR));
  }

  private static String day(LocalDate date) {
    return text("day." + date.getDayOfWeek()) + ", " + dayMonth(date);
  }

  static String dayMonth(LocalDate date) {
    return "%02d/%02d".formatted(date.getDayOfMonth(), date.getMonthValue());
  }
}
