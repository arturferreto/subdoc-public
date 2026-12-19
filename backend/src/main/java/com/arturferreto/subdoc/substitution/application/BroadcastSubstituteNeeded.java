package com.arturferreto.subdoc.substitution.application;

import com.arturferreto.subdoc.academic.application.port.AcademicStore;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.notification.application.port.DeviceStore;
import com.arturferreto.subdoc.notification.application.port.DeviceStore.Device;
import com.arturferreto.subdoc.notification.domain.AppVersion;
import com.arturferreto.subdoc.notification.domain.Notification;
import com.arturferreto.subdoc.substitution.application.ListSubstituteCandidates.Day;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore.Member;
import com.arturferreto.subdoc.substitution.domain.NeededTask;
import com.arturferreto.subdoc.substitution.domain.NotificationPolicy;
import com.arturferreto.subdoc.substitution.domain.NotificationPolicy.Notice;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import com.arturferreto.subdoc.substitution.domain.SubstitutionType;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class BroadcastSubstituteNeeded {

  static final Duration TICK_BUDGET = Duration.ofSeconds(15);

  static final Duration TASK_GRACE = SubstitutionTick.TASK_GRACE;

  private static final int BATCH = 50;
  private static final Logger log = LoggerFactory.getLogger(BroadcastSubstituteNeeded.class);

  private final SubstitutionStore store;
  private final DeviceStore devices;
  private final ListSubstituteCandidates candidates;
  private final RequesterChecks checks;
  private final Clock clock;

  public BroadcastSubstituteNeeded(
      SubstitutionStore store, AcademicStore academic, DeviceStore devices, Clock clock) {
    this.store = store;
    this.devices = devices;
    this.candidates = new ListSubstituteCandidates(store, academic, clock);
    this.checks = new RequesterChecks(store, academic, clock);
    this.clock = clock;
  }

  public void afterCommit(List<NeededTask> tasks) {
    for (NeededTask task : tasks) {
      try {
        process(task);
      } catch (RuntimeException e) {
        log.error("Substitute-needed task {} left for the tick", task.id(), e);
      }
    }
  }

  public long resume() {
    long deadline = System.nanoTime() + TICK_BUDGET.toNanos();
    long done = 0;
    for (NeededTask task : store.findNeededTasks(clock.instant().minus(TASK_GRACE), BATCH)) {
      if (System.nanoTime() >= deadline) {
        break;
      }
      try {
        process(task);
        done++;
      } catch (RuntimeException e) {
        log.error("Substitute-needed task {} not resumed", task.id(), e);
      }
    }
    return done;
  }

  void process(NeededTask task) {
    Instant now = clock.instant();
    List<Substitution> open =
        task.substitutionIds().stream()
            .map(store::find)
            .flatMap(Optional::stream)
            .filter(task::sameWave)
            .filter(s -> waiting(s, now) && checks.isSchoolDay(s.date()))
            .toList();
    List<Member> teachers =
        open.isEmpty()
            ? List.of()
            : store.activeMembers().stream().filter(m -> m.role() == Role.TEACHER).toList();
    Map<LocalDate, Day> days = new HashMap<>();
    Map<UserId, List<Substitution>> freeFor = new LinkedHashMap<>();
    for (Substitution s : open) {
      Day day = days.computeIfAbsent(s.date(), date -> candidates.day(date, teachers));
      for (Member member : candidates.free(s, day)) {
        if (!task.excluded().contains(member.id())) {
          freeFor.computeIfAbsent(member.id(), id -> new ArrayList<>()).add(s);
        }
      }
    }
    Map<UserId, List<Device>> byUser =
        freeFor.isEmpty() ? Map.of() : devices.of(List.copyOf(freeFor.keySet()));
    freeFor
        .keySet()
        .removeIf(
            user ->
                byUser.getOrDefault(user, List.of()).stream()
                    .noneMatch(d -> AppVersion.atLeast(d.appVersion(), AppVersion.VOLUNTEER)));
    store.inTransaction(
        tx -> {
          Set<Substitution> unchanged = new HashSet<>();
          for (Substitution s : open) {
            tx.substitution(s.id())
                .filter(current -> current.version() == s.version())
                .ifPresent(current -> unchanged.add(s));
          }
          List<Notification> notices = new ArrayList<>();
          freeFor.forEach(
              (user, lessons) -> {
                List<Substitution> still = lessons.stream().filter(unchanged::contains).toList();
                if (!still.isEmpty()) {
                  notices.add(notification(task, user, still, now));
                }
              });
          Set<String> sent =
              tx.existingNotifications(notices.stream().map(Notification::id).toList());
          tx.done(task);
          notices.stream().filter(n -> !sent.contains(n.id())).forEach(tx::add);
          return null;
        });
  }

  private Notification notification(
      NeededTask task, UserId to, List<Substitution> lessons, Instant now) {
    boolean grouped = lessons.size() > 1;
    Notice notice =
        grouped
            ? NotificationPolicy.needed(lessons, to)
            : NotificationPolicy.needed(lessons.getFirst(), to);
    Notification notification =
        Notification.of(
                to,
                notice.substitutionId().value(),
                notice.type(),
                notice.title(),
                notice.message(),
                now,
                clock.getZone())
            .withId("sn_" + task.id() + "_" + to.value());
    return grouped ? notification.inLeave(task.leaveId()) : notification;
  }

  private boolean waiting(Substitution s, Instant now) {
    return s.status() == SubstitutionStatus.PENDING_SUBSTITUTE
        && s.type() == SubstitutionType.ACTIVITY_APPLICATION
        && now.isBefore(s.startsAt(clock.getZone()));
  }
}
