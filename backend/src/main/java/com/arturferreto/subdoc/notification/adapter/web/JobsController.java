package com.arturferreto.subdoc.notification.adapter.web;

import com.arturferreto.subdoc.achievement.application.EvaluateAchievements;
import com.arturferreto.subdoc.notification.application.NotificationDispatcher;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.ProblemCode;
import com.arturferreto.subdoc.substitution.application.BroadcastSubstituteNeeded;
import com.arturferreto.subdoc.substitution.application.SendDailyReminders;
import com.arturferreto.subdoc.substitution.application.SendStartingSoonReminders;
import com.arturferreto.subdoc.substitution.application.SubstitutionTick;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
class JobsController {

  private final SubstitutionTick tick;
  private final SendStartingSoonReminders startingSoon;
  private final BroadcastSubstituteNeeded broadcast;
  private final EvaluateAchievements achievements;
  private final NotificationDispatcher dispatcher;
  private final SendDailyReminders reminders;
  private final Clock clock;

  JobsController(
      SubstitutionTick tick,
      SendStartingSoonReminders startingSoon,
      BroadcastSubstituteNeeded broadcast,
      EvaluateAchievements achievements,
      NotificationDispatcher dispatcher,
      SendDailyReminders reminders,
      Clock clock) {
    this.tick = tick;
    this.startingSoon = startingSoon;
    this.broadcast = broadcast;
    this.achievements = achievements;
    this.dispatcher = dispatcher;
    this.reminders = reminders;
    this.clock = clock;
  }

  @PostMapping("/internal/jobs/tick")
  ResponseEntity<Map<String, Object>> tick() {
    Instant startedAt = clock.instant();
    SubstitutionTick.Result result = tick.run();
    long soon = startingSoon.run();
    long needed = broadcast.resume();
    EvaluateAchievements.Result achieved = achievements.run();
    NotificationDispatcher.Resent resent = dispatcher.resendDue();
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("started_at", startedAt.toString());
    body.put("finished_at", clock.instant().toString());
    body.put("completed_substitutions", result.completed());
    body.put("maintenance_tasks_done", result.tasksDone());
    body.put("review_flagged_count", result.reviewFlagged());
    body.put("starting_soon_reminders_created", soon);
    body.put("substitute_needed_tasks_done", needed);
    body.put("achievements_evaluated", achieved.evaluated());
    body.put("achievements_unlocked", achieved.unlocked());
    body.put("notifications_sent", resent.sent());
    body.put("notifications_failed", resent.failed());
    return ResponseEntity.ok(body);
  }

  @PostMapping("/internal/jobs/daily-reminder")
  ResponseEntity<Map<String, Object>> dailyReminder() {
    Instant startedAt = clock.instant();
    SendDailyReminders.Sent sent = reminders.send(LocalDate.now(clock));
    if (!sent.complete()) {
      throw new DomainException(
          ProblemCode.SERVICE_UNAVAILABLE,
          sent.created() + " reminders went out, not all of the day; a retry sends the rest");
    }
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("started_at", startedAt.toString());
    body.put("finished_at", clock.instant().toString());
    body.put("reminders_created", sent.created());
    return ResponseEntity.ok(body);
  }
}
