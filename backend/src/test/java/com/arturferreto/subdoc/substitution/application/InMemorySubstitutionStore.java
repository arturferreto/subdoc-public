package com.arturferreto.subdoc.substitution.application;

import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.achievement.domain.UserAchievements;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.maintenance.domain.MaintenanceTask;
import com.arturferreto.subdoc.notification.domain.Notification;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore.ExportRow;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore.HistoryFilter;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore.HistoryPosition;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionTransaction;
import com.arturferreto.subdoc.substitution.domain.NeededTask;
import com.arturferreto.subdoc.substitution.domain.Release;
import com.arturferreto.subdoc.substitution.domain.ScheduleLock;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionEvent;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import com.arturferreto.subdoc.substitution.domain.SubstitutionSummary;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

public class InMemorySubstitutionStore implements SubstitutionStore {

  private final Map<SubstitutionId, Substitution> substitutions = new HashMap<>();
  private final Map<String, ScheduleLock> locks = new HashMap<>();
  private final Map<String, SubstitutionTransaction.IdempotencyKey> keys = new HashMap<>();
  private final Map<String, SubstitutionTransaction.LeaveKey> leaveKeys = new HashMap<>();
  private final Map<String, Set<String>> acceptancesAnnounced = new HashMap<>();
  private final List<SubstitutionEvent> events = new ArrayList<>();
  private final Map<SubstitutionId, List<Release>> releases = new HashMap<>();
  private final List<MaintenanceTask> tasks = new ArrayList<>();
  private final Map<String, NeededTask> neededTasks = new LinkedHashMap<>();
  private final List<Notification> notifications = new ArrayList<>();
  private final List<List<Notification>> dispatched = new ArrayList<>();
  private final Map<UserId, String> names = new HashMap<>();
  private final List<Member> members = new ArrayList<>();
  private final List<UserId> inactiveUsers = new ArrayList<>();
  private final Map<UserId, UserAchievements> achievements = new HashMap<>();
  private final Set<SubstitutionId> unreadable = new HashSet<>();
  private final List<SubstitutionId> eventReads = new ArrayList<>();
  private boolean released;
  private final Function<UserId, Optional<Teacher>> users;
  private int nextId = 1;

  public InMemorySubstitutionStore() {
    this(id -> Optional.empty());
  }

  public InMemorySubstitutionStore(Function<UserId, Optional<Teacher>> users) {
    this.users = users;
  }

  public void name(UserId id, String name) {
    names.put(id, name);
  }

  public void member(Member member) {
    members.add(member);
    names.put(member.id(), member.name());
  }

  public void lock(ScheduleLock lock) {
    locks.put(lock.id(), lock);
  }

  public Optional<ScheduleLock> lock(String id) {
    return Optional.ofNullable(locks.get(id));
  }

  public Collection<ScheduleLock> locks() {
    return List.copyOf(locks.values());
  }

  public List<SubstitutionEvent> events() {
    return List.copyOf(events);
  }

  public List<Notification> notifications() {
    return List.copyOf(notifications);
  }

  public List<List<Notification>> dispatched() {
    return List.copyOf(dispatched);
  }

  public List<String> lastNotified() {
    return dispatched.getLast().stream()
        .map(notification -> notification.userId().value() + " " + notification.type())
        .toList();
  }

  public Collection<Substitution> all() {
    return substitutions.values();
  }

  @Override
  public SubstitutionId newSubstitutionId() {
    return new SubstitutionId("sub" + nextId++);
  }

  @Override
  public Optional<Substitution> find(SubstitutionId id) {
    return Optional.ofNullable(substitutions.get(id));
  }

  @Override
  public List<Substitution> findWithoutJustification(Collection<SubstitutionId> ids) {
    return ids.stream().map(substitutions::get).filter(java.util.Objects::nonNull).toList();
  }

  @Override
  public Optional<SubstitutionTransaction.IdempotencyKey> findIdempotencyKey(String id) {
    return Optional.ofNullable(keys.get(id));
  }

  @Override
  public Optional<Release> findLastRelease(Substitution substitution) {
    List<Release> found = releases.getOrDefault(substitution.id(), List.of());
    return found.isEmpty() ? Optional.empty() : Optional.of(found.getLast());
  }

  public List<Release> releases(SubstitutionId id) {
    return List.copyOf(releases.getOrDefault(id, List.of()));
  }

  @Override
  public List<Substitution> findOpenFrom(LocalDate from) {
    return substitutions.values().stream()
        .filter(Substitution::isOpen)
        .filter(s -> !s.lastDate().isBefore(from))
        .toList();
  }

  private static final Comparator<HistoryPosition> POSITION =
      Comparator.comparing(HistoryPosition::date)
          .thenComparing(HistoryPosition::startTime)
          .thenComparing(position -> position.id().value());

  @Override
  public List<SubstitutionSummary> findLeaveLessons(String leaveId) {
    return substitutions.values().stream()
        .filter(s -> s.leave() != null && s.leave().id().equals(leaveId))
        .map(SubstitutionSummary::of)
        .toList();
  }

  @Override
  public List<SubstitutionSummary> history(
      HistoryFilter filter, LocalDate from, LocalDate to, HistoryPosition after, int limit) {
    return substitutions.values().stream()
        .map(SubstitutionSummary::of)
        .filter(item -> filter == null || indexed(filter, item))
        .filter(item -> from == null || !item.date().isBefore(from))
        .filter(item -> to == null || !item.date().isAfter(to))
        .filter(item -> after == null || POSITION.compare(HistoryPosition.of(item), after) < 0)
        .sorted(Comparator.comparing(HistoryPosition::of, POSITION.reversed()))
        .limit(limit)
        .toList();
  }

  private static boolean indexed(HistoryFilter filter, SubstitutionSummary item) {
    return switch (filter.field()) {
      case LEAVE -> item.leave() != null && item.leave().id().equals(filter.value());
      case PARTICIPANT -> item.participantIds().contains(new UserId(filter.value()));
      case CLASS -> item.classId().value().equals(filter.value());
      case SUBJECT -> item.subjectId().value().equals(filter.value());
      case COURSE -> item.courseId().value().equals(filter.value());
      case REVIEW_REQUIRED -> item.reviewRequired();
      case TYPE -> item.type().name().equals(filter.value());
    };
  }

  @Override
  public List<Substitution> findOpenOf(UserId participant) {
    return substitutions.values().stream()
        .filter(Substitution::isOpen)
        .filter(s -> s.participantIds().contains(participant))
        .toList();
  }

  @Override
  public void save(MaintenanceTask task) {
    tasks.add(task);
  }

  public List<NeededTask> neededTasks() {
    return List.copyOf(neededTasks.values());
  }

  public void save(NeededTask task) {
    neededTasks.put(task.id(), task);
  }

  @Override
  public List<NeededTask> findNeededTasks(Instant dueBy, int limit) {
    return neededTasks.values().stream()
        .filter(task -> !task.createdAt().isAfter(dueBy))
        .limit(limit)
        .toList();
  }

  public List<MaintenanceTask> tasks() {
    return List.copyOf(tasks);
  }

  @Override
  public List<Member> activeMembers() {
    return List.copyOf(members);
  }

  @Override
  public List<ScheduleLock> findLocks(Collection<ScheduleLock> empties) {
    return empties.stream().map(empty -> locks.getOrDefault(empty.id(), empty)).toList();
  }

  @Override
  public Map<UserId, String> teacherNames(Collection<UserId> ids) {
    Map<UserId, String> found = new HashMap<>();
    ids.stream().filter(names::containsKey).forEach(id -> found.put(id, names.get(id)));
    return found;
  }

  private static final ZoneId CAMPUS = ZoneId.of("America/Sao_Paulo");

  @Override
  public List<ExportRow> findForExport(List<SubstitutionId> ids) {
    return ids.stream()
        .map(substitutions::get)
        .filter(s -> s != null)
        .map(s -> new ExportRow(s, "APP"))
        .toList();
  }

  @Override
  public List<SubstitutionSummary> findWithStatus(Set<SubstitutionStatus> statuses) {
    return substitutions.values().stream()
        .filter(s -> statuses.contains(s.status()))
        .map(SubstitutionSummary::of)
        .toList();
  }

  @Override
  public List<SubstitutionId> findDueForCompletion(Instant now, int limit) {
    return substitutions.values().stream()
        .filter(s -> s.status() == SubstitutionStatus.CONFIRMED)
        .filter(s -> !s.completesAt(CAMPUS).isAfter(now))
        .sorted(Comparator.comparing(s -> s.completesAt(CAMPUS)))
        .limit(limit)
        .map(Substitution::id)
        .toList();
  }

  @Override
  public List<SubstitutionId> findWithDependents() {
    return substitutions.values().stream()
        .filter(s -> !s.dependents().isEmpty())
        .map(Substitution::id)
        .toList();
  }

  @Override
  public List<SubstitutionId> findConfirmedOn(LocalDate day) {
    return substitutions.values().stream()
        .filter(s -> s.status() == SubstitutionStatus.CONFIRMED)
        .filter(
            s ->
                s.date().equals(day) || (s.classSwap() != null && s.classSwap().date().equals(day)))
        .map(Substitution::id)
        .toList();
  }

  @Override
  public List<MaintenanceTask> findPendingTasks(Instant dueBy, int limit) {
    Map<String, MaintenanceTask> last = new LinkedHashMap<>();
    tasks.forEach(task -> last.put(task.id(), task));
    return last.values().stream()
        .filter(task -> task.status() == MaintenanceTask.Status.PENDING)
        .filter(task -> !task.createdAt().isAfter(dueBy))
        .sorted(Comparator.comparing(MaintenanceTask::createdAt))
        .limit(limit)
        .toList();
  }

  @Override
  public List<Substitution> findCompletedOf(UserId participant) {
    return completedOf(participant);
  }

  private List<Substitution> completedOf(UserId participant) {
    return substitutions.values().stream()
        .filter(s -> s.status() == SubstitutionStatus.COMPLETED)
        .filter(s -> s.participantIds().contains(participant))
        .toList();
  }

  public void event(SubstitutionEvent event) {
    events.add(event);
  }

  public void unreadableEvents(SubstitutionId id) {
    unreadable.add(id);
  }

  @Override
  public List<SubstitutionEvent> findEvents(SubstitutionId id) {
    if (unreadable.contains(id)) {
      throw new IllegalStateException("Unreadable events of " + id.value());
    }
    eventReads.add(id);
    return events.stream()
        .filter(event -> event.substitutionId().equals(id))
        .sorted(Comparator.comparing(SubstitutionEvent::createdAt))
        .toList();
  }

  public List<SubstitutionId> eventReads() {
    return List.copyOf(eventReads);
  }

  @Override
  public UserAchievements findAchievements(UserId userId) {
    return achievements.getOrDefault(userId, UserAchievements.none(userId));
  }

  public Map<UserId, UserAchievements> achievements() {
    return Map.copyOf(achievements);
  }

  @Override
  public List<UserId> findStaleAchievements(int limit) {
    return achievements.values().stream()
        .filter(UserAchievements::stale)
        .map(UserAchievements::userId)
        .sorted(Comparator.comparing(UserId::value))
        .limit(limit)
        .toList();
  }

  public void inactiveUser(UserId id) {
    inactiveUsers.add(id);
  }

  @Override
  public boolean achievementsReleased() {
    return released;
  }

  @Override
  public void releaseAchievements() {
    List<UserId> users = new ArrayList<>(inactiveUsers);
    members.forEach(member -> users.add(member.id()));
    users.forEach(
        id -> {
          UserAchievements stored = findAchievements(id);
          achievements.put(id, new UserAchievements(id, stored.unlocked(), true, true));
        });
    released = true;
  }

  @Override
  public <T> T inTransaction(Function<SubstitutionTransaction, T> work) {
    Tx tx = new Tx();
    T result = work.apply(tx);
    tx.achievements.forEach(a -> achievements.put(a.userId(), a));
    tx.doneTasks.forEach(neededTasks::remove);
    tx.stale.forEach(
        id -> {
          UserAchievements stored = findAchievements(id);
          achievements.put(
              id, new UserAchievements(id, stored.unlocked(), true, stored.backfill()));
        });
    tx.substitutions.forEach(s -> substitutions.put(s.id(), s));
    tx.locks.forEach(lock -> locks.put(lock.id(), lock));
    tx.keys.forEach(key -> keys.put(key.id(), key));
    tx.leaveKeys.forEach(key -> leaveKeys.put(key.id(), key));
    acceptancesAnnounced.putAll(tx.acceptancesAnnounced);
    events.addAll(tx.events);
    tx.releases.forEach(
        (id, list) -> releases.computeIfAbsent(id, key -> new ArrayList<>()).addAll(list));
    notifications.addAll(tx.notifications);
    if (!tx.notifications.isEmpty()) {
      dispatched.add(List.copyOf(tx.notifications));
    }
    return result;
  }

  private final class Tx implements SubstitutionTransaction {

    private final List<Substitution> substitutions = new ArrayList<>();
    private final List<ScheduleLock> locks = new ArrayList<>();
    private final List<IdempotencyKey> keys = new ArrayList<>();
    private final List<LeaveKey> leaveKeys = new ArrayList<>();
    private final Map<String, Set<String>> acceptancesAnnounced = new HashMap<>();
    private final List<SubstitutionEvent> events = new ArrayList<>();
    private final Map<SubstitutionId, List<Release>> releases = new HashMap<>();
    private final List<Notification> notifications = new ArrayList<>();
    private final List<UserAchievements> achievements = new ArrayList<>();
    private final List<UserId> stale = new ArrayList<>();
    private final List<String> doneTasks = new ArrayList<>();
    private boolean wrote;

    private void read() {
      if (wrote) {
        throw new IllegalStateException("A read after a write in the same transaction");
      }
    }

    private void write() {
      wrote = true;
    }

    @Override
    public void add(SubstitutionId substitutionId, Release release) {
      write();
      releases.computeIfAbsent(substitutionId, key -> new ArrayList<>()).add(release);
    }

    @Override
    public Optional<IdempotencyKey> idempotencyKey(String id) {
      read();
      return Optional.ofNullable(InMemorySubstitutionStore.this.keys.get(id));
    }

    @Override
    public Optional<LeaveKey> leaveKey(String id) {
      read();
      return Optional.ofNullable(InMemorySubstitutionStore.this.leaveKeys.get(id));
    }

    @Override
    public void save(LeaveKey key) {
      write();
      leaveKeys.add(key);
    }

    @Override
    public Set<String> acceptancesAnnounced(String leaveId) {
      read();
      return InMemorySubstitutionStore.this.acceptancesAnnounced.getOrDefault(leaveId, Set.of());
    }

    @Override
    public void saveAcceptancesAnnounced(String leaveId, Set<String> lessons, Instant expiresAt) {
      write();
      acceptancesAnnounced.put(leaveId, Set.copyOf(lessons));
    }

    @Override
    public Optional<Substitution> substitution(SubstitutionId id) {
      read();
      return find(id);
    }

    @Override
    public Optional<Teacher> teacher(UserId id) {
      read();
      return users.apply(id);
    }

    @Override
    public ScheduleLock scheduleLock(ScheduleLock empty) {
      read();
      return InMemorySubstitutionStore.this.locks.getOrDefault(empty.id(), empty);
    }

    @Override
    public List<UserId> activeAdmins() {
      read();
      return members.stream()
          .filter(member -> member.role() == Role.ADMIN)
          .map(Member::id)
          .filter(id -> users.apply(id).map(Teacher::active).orElse(true))
          .toList();
    }

    @Override
    public void save(Substitution substitution) {
      write();
      substitutions.add(substitution);
    }

    @Override
    public void add(SubstitutionEvent event) {
      write();
      events.add(event);
    }

    @Override
    public void save(ScheduleLock lock) {
      write();
      locks.add(lock);
    }

    @Override
    public void save(IdempotencyKey key) {
      write();
      keys.add(key);
    }

    @Override
    public Set<String> existingNotifications(Collection<String> ids) {
      read();
      return InMemorySubstitutionStore.this.notifications.stream()
          .map(Notification::id)
          .filter(ids::contains)
          .collect(Collectors.toSet());
    }

    @Override
    public void add(Notification notification) {
      write();
      notifications.add(notification);
    }

    @Override
    public UserAchievements achievements(UserId userId) {
      read();
      return findAchievements(userId);
    }

    @Override
    public List<Substitution> completedOf(UserId participant) {
      read();
      return InMemorySubstitutionStore.this.completedOf(participant);
    }

    @Override
    public void save(UserAchievements achievements) {
      write();
      this.achievements.add(achievements);
    }

    @Override
    public void markAchievementsStale(UserId userId) {
      write();
      stale.add(userId);
    }

    @Override
    public void leftWithoutSubstitute(List<Substitution> lessons) {}

    @Override
    public void done(NeededTask task) {
      write();
      doneTasks.add(task.id());
    }
  }
}
