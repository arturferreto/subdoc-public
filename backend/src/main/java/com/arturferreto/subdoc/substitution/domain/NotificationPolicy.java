package com.arturferreto.subdoc.substitution.domain;

import static com.arturferreto.subdoc.notification.domain.NotificationTexts.text;

import com.arturferreto.subdoc.academic.domain.LocalTimeRange;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.notification.domain.NotificationType;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class NotificationPolicy {

  public record Notice(
      UserId to,
      SubstitutionId substitutionId,
      NotificationType type,
      String title,
      String message) {

    public Notice {
      Objects.requireNonNull(substitutionId, "substitutionId");
      Objects.requireNonNull(type, "type");
      Objects.requireNonNull(title, "title");
      Objects.requireNonNull(message, "message");
    }
  }

  private NotificationPolicy() {}

  public static List<Notice> created(Substitution s) {
    List<Notice> notices = new ArrayList<>();
    if (s.substitute() != null) {
      notices.add(requested(s));
    }
    if (!s.createdBy().id().equals(s.requester().id())) {
      notices.add(
          toRequester(
              s,
              NotificationType.SUBSTITUTION_CREATED_FOR_YOU,
              text("SUBSTITUTION_CREATED_FOR_YOU", s.createdBy().name())));
    }
    notices.add(
        s.substitute() != null
            ? toAdmins(s, NotificationType.ADMIN_NEW_SUBSTITUTION, text("ADMIN_NEW_SUBSTITUTION"))
            : pendingForAdmins(s));
    return notices;
  }

  public static List<Notice> edited(Edited edited, Person actor) {
    Substitution before = edited.before();
    Substitution s = edited.after();
    boolean byAdmin = !actor.id().equals(s.requester().id());
    List<Notice> notices = new ArrayList<>();
    if (edited.substituteChanged()) {
      if (s.substitute() != null) {
        notices.add(requested(s));
      }
      if (before.substitute() != null) {
        notices.add(
            new Notice(
                before.substitute().id(),
                s.id(),
                NotificationType.SUBSTITUTE_REMOVED,
                text(before.classSwap() == null ? "SUBSTITUTE_REMOVED" : "SUBSTITUTE_REMOVED.swap"),
                about(s)));
      }
      if (s.substitute() == null) {
        if (byAdmin) {
          notices.add(
              toRequester(
                  s,
                  NotificationType.SUBSTITUTE_REMOVED,
                  text("SUBSTITUTE_REMOVED.by", actor.name(), before.substitute().name())));
        }
        notices.add(pendingForAdmins(s));
      } else if (byAdmin) {
        notices.add(updatedForRequester(s, actor));
      }
      return notices;
    }
    if (!edited.relevant()) {
      return notices;
    }
    if (s.substitute() != null) {
      notices.add(
          new Notice(
              s.substitute().id(),
              s.id(),
              NotificationType.SUBSTITUTION_UPDATED,
              text(
                  edited.requiresReconfirmation()
                      ? "SUBSTITUTION_UPDATED.reconfirm"
                      : "SUBSTITUTION_UPDATED",
                  actor.name()),
              about(s)));
    }
    if (byAdmin) {
      notices.add(updatedForRequester(s, actor));
    }
    return notices;
  }

  public static List<Notice> accepted(Substitution s) {
    Person by = s.confirmation().by();
    Person substitute = s.substitute();
    if (by.id().equals(substitute.id())) {
      return List.of(
          toRequester(
              s,
              NotificationType.SUBSTITUTE_ACCEPTED,
              text(
                  s.classSwap() == null ? "SUBSTITUTE_ACCEPTED" : "SUBSTITUTE_ACCEPTED.swap",
                  substitute.name())));
    }
    return List.of(
        toRequester(
            s,
            NotificationType.SUBSTITUTE_ACCEPTED,
            text("SUBSTITUTE_ACCEPTED.for", by.name(), substitute.name())),
        new Notice(
            substitute.id(),
            s.id(),
            NotificationType.ACTED_ON_YOUR_BEHALF,
            text("ACTED_ON_YOUR_BEHALF.accepted", by.name()),
            about(s)));
  }

  public static List<Notice> volunteered(Substitution s) {
    String name = s.substitute().name();
    return List.of(
        toRequester(
            s, NotificationType.SUBSTITUTE_VOLUNTEERED, text("SUBSTITUTE_VOLUNTEERED", name)),
        new Notice(
            null,
            s.id(),
            NotificationType.SUBSTITUTE_VOLUNTEERED,
            text("SUBSTITUTE_VOLUNTEERED.admin", name, s.requester().name()),
            lesson(s)));
  }

  public static Notice needed(Substitution s, UserId to) {
    return new Notice(
        to, s.id(), NotificationType.SUBSTITUTE_NEEDED, text("SUBSTITUTE_NEEDED"), about(s));
  }

  public static Notice needed(List<Substitution> lessons, UserId to) {
    Substitution first = lessons.getFirst();
    LeaveRef leave = first.leave();
    return new Notice(
        to,
        first.id(),
        NotificationType.SUBSTITUTE_NEEDED,
        text("SUBSTITUTE_NEEDED.many", String.valueOf(lessons.size())),
        text(
            "SUBSTITUTE_NEEDED.leave",
            first.requester().name(),
            leave.startDate().equals(leave.endDate())
                ? dayMonth(leave.startDate())
                : text("period", dayMonth(leave.startDate()), dayMonth(leave.endDate()))));
  }

  public static List<Notice> released(Substitution before, Released released) {
    Release release = released.release();
    Substitution s = released.substitution();
    Person teacher = release.teacher();
    Person by = release.actedBy();
    if (release.kind() == Release.Kind.WITHDRAWN) {
      String title = text("SUBSTITUTE_WITHDRAWN", teacher.name());
      return List.of(
          new Notice(
              s.requester().id(),
              s.id(),
              NotificationType.SUBSTITUTE_WITHDRAWN,
              title,
              seeReason(lesson(s))),
          new Notice(null, s.id(), NotificationType.SUBSTITUTE_WITHDRAWN, title, about(s)));
    }
    List<Notice> notices = new ArrayList<>();
    notices.add(
        new Notice(
            s.requester().id(),
            s.id(),
            NotificationType.SUBSTITUTE_DECLINED,
            by == null
                ? text(
                    before.classSwap() == null ? "SUBSTITUTE_DECLINED" : "SUBSTITUTE_DECLINED.swap",
                    teacher.name())
                : text("SUBSTITUTE_DECLINED.for", by.name(), teacher.name()),
            seeReason(lesson(s))));
    if (by != null) {
      notices.add(
          new Notice(
              teacher.id(),
              s.id(),
              NotificationType.ACTED_ON_YOUR_BEHALF,
              text("ACTED_ON_YOUR_BEHALF.declined", by.name()),
              seeReason(about(s))));
    }
    notices.add(pendingForAdmins(s));
    return notices;
  }

  public static List<Notice> cancelled(Substitution before, Substitution s) {
    String title = text("SUBSTITUTION_CANCELLED", s.cancellation().by().name());
    List<Notice> notices = new ArrayList<>();
    notices.add(
        new Notice(
            s.requester().id(),
            s.id(),
            NotificationType.SUBSTITUTION_CANCELLED,
            title,
            seeReason(lesson(s))));
    if (s.substitute() != null) {
      notices.add(
          new Notice(
              s.substitute().id(),
              s.id(),
              NotificationType.SUBSTITUTION_CANCELLED,
              title,
              seeReason(about(s))));
    }
    if (before.status() == SubstitutionStatus.PENDING_SUBSTITUTE) {
      notices.add(toAdmins(s, NotificationType.SUBSTITUTION_CANCELLED, title));
    }
    return notices;
  }

  public static List<Notice> reopened(Substitution before, Substitution s) {
    List<Notice> notices = new ArrayList<>();
    if (s.substitute() != null) {
      notices.add(requested(s));
    }
    Person by = s.reopening().by();
    if (!by.id().equals(s.requester().id())) {
      notices.add(
          toRequester(
              s, NotificationType.SUBSTITUTION_REOPENED, text("SUBSTITUTION_REOPENED", by.name())));
    }
    if (s.substitute() == null) {
      notices.add(pendingForAdmins(s));
    }
    return notices;
  }

  public static List<Notice> reviewRequired(Substitution s) {
    String title = text("REVIEW_REQUIRED");
    List<Notice> notices = new ArrayList<>();
    notices.add(toRequester(s, NotificationType.REVIEW_REQUIRED, title));
    if (s.substitute() != null) {
      notices.add(
          new Notice(
              s.substitute().id(), s.id(), NotificationType.REVIEW_REQUIRED, title, about(s)));
    }
    notices.add(toAdmins(s, NotificationType.REVIEW_REQUIRED, title));
    return notices;
  }

  public static List<Notice> userDeactivated(Substitution before, Substitution s) {
    if (s.status() == SubstitutionStatus.CANCELLED) {
      return s.substitute() == null
          ? List.of()
          : List.of(
              new Notice(
                  s.substitute().id(),
                  s.id(),
                  NotificationType.SUBSTITUTION_AUTO_CANCELLED,
                  text("SUBSTITUTION_AUTO_CANCELLED"),
                  about(s)));
    }
    return List.of(
        toRequester(
            s,
            NotificationType.SUBSTITUTE_REMOVED,
            text("SUBSTITUTE_REMOVED.deactivated", before.substitute().name())),
        pendingForAdmins(s));
  }

  public static List<Notice> reminder(Substitution s, LocalDate today) {
    ClassSwap swap = s.classSwap();
    if (swap != null) {
      String title =
          text(
              "DAILY_REMINDER.swap",
              (today.equals(swap.date()) ? swap.range() : s.range()).start().toString());
      return List.of(
          toRequester(s, NotificationType.DAILY_REMINDER, title),
          new Notice(
              s.substitute().id(), s.id(), NotificationType.DAILY_REMINDER, title, about(s)));
    }
    String at = s.range().start().toString();
    return List.of(
        toRequester(
            s,
            NotificationType.DAILY_REMINDER,
            text("DAILY_REMINDER.requester", s.substitute().name(), at)),
        new Notice(
            s.substitute().id(),
            s.id(),
            NotificationType.DAILY_REMINDER,
            text("DAILY_REMINDER", at),
            about(s)));
  }

  static final Duration STARTING_SOON = Duration.ofHours(1);

  static final LocalTime EARLY = LocalTime.of(7, 45);

  static final Duration JUST_CONFIRMED = Duration.ofMinutes(15);

  public static List<Notice> startingSoon(Substitution s, Instant now, ZoneId zone) {
    if (s.status() != SubstitutionStatus.CONFIRMED
        || s.confirmation() == null
        || now.isBefore(s.confirmation().at().plus(JUST_CONFIRMED))) {
      return List.of();
    }
    ClassSwap swap = s.classSwap();
    List<Notice> notices = new ArrayList<>();
    if (soon(s.date(), s.range(), now, zone)) {
      notices.add(
          swap == null
              ? new Notice(
                  s.substitute().id(),
                  s.id(),
                  NotificationType.SUBSTITUTION_STARTING_SOON,
                  text("STARTING_SOON"),
                  lesson(s))
              : swapSoon(s, s.substitute(), s.requester(), s.date(), s.range(), swap.lesson()));
    }
    if (swap != null && soon(swap.date(), swap.range(), now, zone)) {
      notices.add(
          swapSoon(s, s.requester(), swap.teacher(), swap.date(), swap.range(), s.lesson()));
    }
    return notices;
  }

  private static boolean soon(LocalDate date, LocalTimeRange range, Instant now, ZoneId zone) {
    Instant start = date.atTime(range.start()).atZone(zone).toInstant();
    return range.start().isAfter(EARLY)
        && now.isBefore(start)
        && !start.isAfter(now.plus(STARTING_SOON));
  }

  private static Notice swapSoon(
      Substitution s,
      Person to,
      Person other,
      LocalDate date,
      LocalTimeRange range,
      LessonRef taught) {
    return new Notice(
        to.id(),
        s.id(),
        NotificationType.SUBSTITUTION_STARTING_SOON,
        text("STARTING_SOON.swap"),
        text(
            "STARTING_SOON.swap.message",
            other.name(),
            text(
                "lesson",
                weekday(date),
                dayMonth(date),
                range.start().toString(),
                range.end().toString(),
                taught.subjectName(),
                taught.className())));
  }

  private static Notice requested(Substitution s) {
    return new Notice(
        s.substitute().id(),
        s.id(),
        NotificationType.SUBSTITUTE_REQUESTED,
        text(s.classSwap() == null ? "SUBSTITUTE_REQUESTED" : "SUBSTITUTE_REQUESTED.swap"),
        about(s));
  }

  private static Notice updatedForRequester(Substitution s, Person actor) {
    return toRequester(
        s, NotificationType.SUBSTITUTION_UPDATED, text("SUBSTITUTION_UPDATED", actor.name()));
  }

  private static Notice pendingForAdmins(Substitution s) {
    return toAdmins(s, NotificationType.ADMIN_PENDING_SUBSTITUTE, text("ADMIN_PENDING_SUBSTITUTE"));
  }

  private static Notice toRequester(Substitution s, NotificationType type, String title) {
    return new Notice(s.requester().id(), s.id(), type, title, lesson(s));
  }

  private static Notice toAdmins(Substitution s, NotificationType type, String title) {
    return new Notice(null, s.id(), type, title, about(s));
  }

  private static String about(Substitution s) {
    return text("about", s.requester().name(), lesson(s));
  }

  private static String seeReason(String message) {
    return text("see-reason", message);
  }

  private static String lesson(Substitution s) {
    ClassSwap swap = s.classSwap();
    if (swap != null) {
      return text(
          "lesson.swap",
          weekday(s.date()),
          dayMonth(s.date()),
          weekday(swap.date()),
          dayMonth(swap.date()),
          s.lesson().className());
    }
    return text(
        "lesson",
        weekday(s.date()),
        dayMonth(s.date()),
        s.range().start().toString(),
        s.range().end().toString(),
        s.lesson().subjectName(),
        s.lesson().className());
  }

  private static String weekday(LocalDate date) {
    return text("day." + date.getDayOfWeek());
  }

  private static String dayMonth(LocalDate date) {
    return "%02d/%02d".formatted(date.getDayOfMonth(), date.getMonthValue());
  }
}
