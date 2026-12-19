package com.arturferreto.subdoc.substitution.adapter.firestore;

import static com.arturferreto.subdoc.platform.firebase.FirestoreCalls.await;
import static com.arturferreto.subdoc.platform.firebase.FirestoreCalls.timestamp;
import static com.arturferreto.subdoc.substitution.adapter.firestore.SubstitutionDocuments.DETAILS;
import static com.arturferreto.subdoc.substitution.adapter.firestore.SubstitutionDocuments.EVENTS;
import static com.arturferreto.subdoc.substitution.adapter.firestore.SubstitutionDocuments.IDEMPOTENCY_KEYS;
import static com.arturferreto.subdoc.substitution.adapter.firestore.SubstitutionDocuments.LOCKS;
import static com.arturferreto.subdoc.substitution.adapter.firestore.SubstitutionDocuments.PRIVATE;
import static com.arturferreto.subdoc.substitution.adapter.firestore.SubstitutionDocuments.RELEASES;
import static com.arturferreto.subdoc.substitution.adapter.firestore.SubstitutionDocuments.SUBSTITUTIONS;

import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.achievement.domain.UserAchievements;
import com.arturferreto.subdoc.identity.adapter.firestore.UserDocuments;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.maintenance.adapter.firestore.MaintenanceTaskDocuments;
import com.arturferreto.subdoc.maintenance.domain.MaintenanceTask;
import com.arturferreto.subdoc.notification.adapter.firestore.NotificationDocuments;
import com.arturferreto.subdoc.notification.application.NotificationDispatcher;
import com.arturferreto.subdoc.notification.domain.Notification;
import com.arturferreto.subdoc.substitution.application.BroadcastSubstituteNeeded;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore.ExportRow;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionTransaction;
import com.arturferreto.subdoc.substitution.domain.NeededTask;
import com.arturferreto.subdoc.substitution.domain.Release;
import com.arturferreto.subdoc.substitution.domain.ScheduleLock;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionEvent;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import com.arturferreto.subdoc.substitution.domain.SubstitutionSummary;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.cloud.firestore.FieldPath;
import com.google.cloud.firestore.Firestore;
import com.google.cloud.firestore.Query;
import com.google.cloud.firestore.QueryDocumentSnapshot;
import com.google.cloud.firestore.SetOptions;
import com.google.cloud.firestore.Transaction;
import com.google.cloud.firestore.WriteBatch;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
class FirestoreSubstitutionStore implements SubstitutionStore {

  private static final Logger log = LoggerFactory.getLogger(FirestoreSubstitutionStore.class);

  private static final Set<String> OPEN =
      Set.of(
          SubstitutionStatus.PENDING_SUBSTITUTE.name(),
          SubstitutionStatus.WAITING_CONFIRMATION.name(),
          SubstitutionStatus.CONFIRMED.name());

  private final Firestore firestore;
  private final Clock clock;
  private final NotificationDispatcher dispatcher;

  private final boolean neededEnabled;

  private final ObjectProvider<BroadcastSubstituteNeeded> broadcast;

  FirestoreSubstitutionStore(
      Firestore firestore,
      Clock clock,
      NotificationDispatcher dispatcher,
      @Value("${app.volunteer-broadcast.enabled:false}") boolean neededEnabled,
      ObjectProvider<BroadcastSubstituteNeeded> broadcast) {
    this.firestore = firestore;
    this.clock = clock;
    this.dispatcher = dispatcher;
    this.neededEnabled = neededEnabled;
    this.broadcast = broadcast;
  }

  @Override
  public SubstitutionId newSubstitutionId() {
    return new SubstitutionId(firestore.collection(SUBSTITUTIONS).document().getId());
  }

  @Override
  public Optional<Substitution> find(SubstitutionId id) {
    DocumentReference ref = substitution(id);
    DocumentSnapshot doc = await(ref.get());
    if (!doc.exists()) {
      return Optional.empty();
    }
    return Optional.of(SubstitutionDocuments.substitution(doc, await(details(ref).get())));
  }

  @Override
  public List<Substitution> findWithoutJustification(Collection<SubstitutionId> ids) {
    if (ids.isEmpty()) {
      return List.of();
    }
    return await(
            firestore.getAll(
                ids.stream().map(this::substitution).toArray(DocumentReference[]::new)))
        .stream()
        .filter(DocumentSnapshot::exists)
        .map(doc -> SubstitutionDocuments.substitution(doc, ""))
        .toList();
  }

  @Override
  public Optional<SubstitutionTransaction.IdempotencyKey> findIdempotencyKey(String id) {
    DocumentSnapshot doc = await(firestore.collection(IDEMPOTENCY_KEYS).document(id).get());
    return doc.exists() ? Optional.of(SubstitutionDocuments.idempotencyKey(doc)) : Optional.empty();
  }

  @Override
  public Optional<Release> findLastRelease(Substitution substitution) {
    return await(
            substitution(substitution.id())
                .collection(RELEASES)
                .orderBy("released_at", Query.Direction.DESCENDING)
                .limit(1)
                .get())
        .getDocuments()
        .stream()
        .findFirst()
        .map(doc -> SubstitutionDocuments.release(doc, substitution.requester().id()));
  }

  @Override
  public List<Substitution> findOpenFrom(LocalDate from) {
    return open(
        firestore
            .collection(SUBSTITUTIONS)
            .whereGreaterThanOrEqualTo(
                "completes_at", timestamp(from.atStartOfDay(clock.getZone()).toInstant())));
  }

  @Override
  public List<SubstitutionSummary> findLeaveLessons(String leaveId) {
    return await(firestore.collection(SUBSTITUTIONS).whereEqualTo("leave.id", leaveId).get())
        .getDocuments()
        .stream()
        .map(SubstitutionDocuments::summary)
        .toList();
  }

  @Override
  public List<SubstitutionSummary> history(
      HistoryFilter filter, LocalDate from, LocalDate to, HistoryPosition after, int limit) {
    Query query = firestore.collection(SUBSTITUTIONS);
    if (filter != null) {
      query =
          switch (filter.field()) {
            case LEAVE -> query.whereEqualTo("leave.id", filter.value());
            case PARTICIPANT -> query.whereArrayContains("participant_ids", filter.value());
            case CLASS -> query.whereEqualTo("class_id", filter.value());
            case SUBJECT -> query.whereEqualTo("subject_id", filter.value());
            case COURSE -> query.whereEqualTo("course_id", filter.value());
            case REVIEW_REQUIRED -> query.whereEqualTo("review_required", true);
            case TYPE -> query.whereEqualTo("substitution_type", filter.value());
          };
    }
    if (from != null) {
      query = query.whereGreaterThanOrEqualTo("substitution_date", from.toString());
    }
    if (to != null) {
      query = query.whereLessThanOrEqualTo("substitution_date", to.toString());
    }
    query =
        query
            .orderBy("substitution_date", Query.Direction.DESCENDING)
            .orderBy("start_time", Query.Direction.DESCENDING)
            .orderBy(FieldPath.documentId(), Query.Direction.DESCENDING);
    if (after != null) {
      query =
          query.startAfter(
              after.date().toString(), after.startTime().toString(), after.id().value());
    }
    return await(query.limit(limit).get()).getDocuments().stream()
        .map(SubstitutionDocuments::summary)
        .toList();
  }

  @Override
  public List<Substitution> findOpenOf(UserId participant) {
    return open(
        firestore
            .collection(SUBSTITUTIONS)
            .whereArrayContains("participant_ids", participant.value()));
  }

  private List<Substitution> open(Query query) {
    List<QueryDocumentSnapshot> open =
        await(query.get()).getDocuments().stream()
            .filter(doc -> OPEN.contains(doc.getString("status")))
            .toList();
    if (open.isEmpty()) {
      return List.of();
    }
    Map<String, DocumentSnapshot> details = new HashMap<>();
    await(
            firestore.getAll(
                open.stream()
                    .map(doc -> details(doc.getReference()))
                    .toArray(DocumentReference[]::new)))
        .forEach(doc -> details.put(doc.getReference().getParent().getParent().getId(), doc));
    return open.stream()
        .map(doc -> SubstitutionDocuments.substitution(doc, details.get(doc.getId())))
        .toList();
  }

  @Override
  public void save(MaintenanceTask task) {
    await(
        firestore
            .collection(MaintenanceTaskDocuments.MAINTENANCE_TASKS)
            .document(task.id())
            .set(MaintenanceTaskDocuments.fields(task)));
  }

  @Override
  public List<Member> activeMembers() {
    return await(
            firestore
                .collection(UserDocuments.COLLECTION)
                .whereEqualTo(UserDocuments.IS_ACTIVE, true)
                .get())
        .getDocuments()
        .stream()
        .flatMap(doc -> member(doc).stream())
        .toList();
  }

  private static Optional<Member> member(DocumentSnapshot doc) {
    String role = doc.getString(UserDocuments.ROLE);
    String name = doc.getString(UserDocuments.NAME);
    if (name == null || role == null || !(role.equals("TEACHER") || role.equals("ADMIN"))) {
      log.warn("User {} has no name or an unknown role; left out of the candidates", doc.getId());
      return Optional.empty();
    }
    Long count = doc.getLong(UserDocuments.ACTIVE_SCHEDULE_COUNT);
    return Optional.of(
        new Member(
            new UserId(doc.getId()),
            name,
            doc.getString(UserDocuments.EMAIL),
            doc.getString(UserDocuments.PHOTO_URL),
            Role.valueOf(role),
            count == null ? 0 : count));
  }

  @Override
  public List<ScheduleLock> findLocks(Collection<ScheduleLock> empties) {
    if (empties.isEmpty()) {
      return List.of();
    }
    DocumentReference[] refs =
        empties.stream()
            .map(empty -> firestore.collection(LOCKS).document(empty.id()))
            .toArray(DocumentReference[]::new);
    Map<String, ScheduleLock> stored = new HashMap<>();
    await(firestore.getAll(refs)).stream()
        .filter(DocumentSnapshot::exists)
        .forEach(doc -> stored.put(doc.getId(), SubstitutionDocuments.lock(doc)));
    return empties.stream().map(empty -> stored.getOrDefault(empty.id(), empty)).toList();
  }

  @Override
  public Map<UserId, String> teacherNames(Collection<UserId> ids) {
    Map<UserId, String> names = new HashMap<>();
    if (ids.isEmpty()) {
      return names;
    }
    DocumentReference[] refs =
        ids.stream()
            .map(id -> firestore.collection(UserDocuments.DIRECTORY).document(id.value()))
            .toArray(DocumentReference[]::new);
    await(firestore.getAll(refs)).stream()
        .filter(DocumentSnapshot::exists)
        .forEach(doc -> names.put(new UserId(doc.getId()), doc.getString(UserDocuments.NAME)));
    return names;
  }

  @Override
  public List<ExportRow> findForExport(List<SubstitutionId> ids) {
    if (ids.isEmpty()) {
      return List.of();
    }
    List<DocumentReference> refs = ids.stream().map(this::substitution).toList();
    Map<String, DocumentSnapshot> details = new HashMap<>();
    await(
            firestore.getAll(
                refs.stream().map(ref -> details(ref)).toArray(DocumentReference[]::new)))
        .forEach(doc -> details.put(doc.getReference().getParent().getParent().getId(), doc));
    return await(firestore.getAll(refs.toArray(DocumentReference[]::new))).stream()
        .filter(DocumentSnapshot::exists)
        .map(doc -> new ExportRow(exported(doc, details.get(doc.getId())), doc.getString("origin")))
        .toList();
  }

  private static Substitution exported(DocumentSnapshot doc, DocumentSnapshot details) {
    String justification =
        details == null || !details.exists() ? null : details.getString("justification");
    if (justification == null) {
      log.warn("Substitution {} has no justification; exported without it", doc.getId());
    }
    return SubstitutionDocuments.substitution(doc, justification == null ? "" : justification);
  }

  @Override
  public List<SubstitutionSummary> findWithStatus(Set<SubstitutionStatus> statuses) {
    return await(
            firestore
                .collection(SUBSTITUTIONS)
                .whereIn("status", statuses.stream().map(Enum::name).toList())
                .get())
        .getDocuments()
        .stream()
        .map(SubstitutionDocuments::summary)
        .toList();
  }

  @Override
  public List<SubstitutionId> findDueForCompletion(Instant now, int limit) {
    return ids(
        firestore
            .collection(SUBSTITUTIONS)
            .whereEqualTo("status", SubstitutionStatus.CONFIRMED.name())
            .whereLessThanOrEqualTo("completes_at", timestamp(now))
            .orderBy("completes_at")
            .limit(limit));
  }

  @Override
  public List<SubstitutionId> findWithDependents() {
    return ids(firestore.collection(SUBSTITUTIONS).whereEqualTo("has_dependents", true));
  }

  @Override
  public List<SubstitutionId> findConfirmedOn(LocalDate day) {
    Set<SubstitutionId> ids = new LinkedHashSet<>();
    for (String field : List.of("substitution_date", "class_swap.swap_date")) {
      ids.addAll(
          ids(
              firestore
                  .collection(SUBSTITUTIONS)
                  .whereEqualTo(field, day.toString())
                  .whereEqualTo("status", SubstitutionStatus.CONFIRMED.name())));
    }
    return List.copyOf(ids);
  }

  @Override
  public List<NeededTask> findNeededTasks(Instant dueBy, int limit) {
    return await(
            firestore
                .collection(NeededTaskDocuments.COLLECTION)
                .whereLessThanOrEqualTo("created_at", timestamp(dueBy))
                .orderBy("created_at")
                .limit(limit)
                .get())
        .getDocuments()
        .stream()
        .map(NeededTaskDocuments::task)
        .toList();
  }

  @Override
  public List<MaintenanceTask> findPendingTasks(Instant dueBy, int limit) {
    return await(
            firestore
                .collection(MaintenanceTaskDocuments.MAINTENANCE_TASKS)
                .whereEqualTo("status", MaintenanceTask.Status.PENDING.name())
                .whereLessThanOrEqualTo("next_attempt_at", timestamp(dueBy))
                .orderBy("next_attempt_at")
                .limit(limit)
                .get())
        .getDocuments()
        .stream()
        .map(MaintenanceTaskDocuments::task)
        .toList();
  }

  private List<SubstitutionId> ids(Query query) {
    return await(query.get()).getDocuments().stream()
        .map(doc -> new SubstitutionId(doc.getId()))
        .toList();
  }

  @Override
  public List<Substitution> findCompletedOf(UserId participant) {
    return completed(await(participating(participant).get()).getDocuments());
  }

  private Query participating(UserId participant) {
    return firestore
        .collection(SUBSTITUTIONS)
        .whereArrayContains("participant_ids", participant.value());
  }

  private static List<Substitution> completed(List<QueryDocumentSnapshot> docs) {
    return docs.stream()
        .filter(doc -> SubstitutionStatus.COMPLETED.name().equals(doc.getString("status")))
        .map(doc -> SubstitutionDocuments.substitution(doc, ""))
        .toList();
  }

  @Override
  public List<SubstitutionEvent> findEvents(SubstitutionId id) {
    return await(substitution(id).collection(EVENTS).orderBy("created_at").get())
        .getDocuments()
        .stream()
        .map(SubstitutionDocuments::event)
        .toList();
  }

  @Override
  public UserAchievements findAchievements(UserId userId) {
    return AchievementDocuments.achievements(userId, await(achievements(userId).get()));
  }

  @Override
  public List<UserId> findStaleAchievements(int limit) {
    return await(
            firestore
                .collection(AchievementDocuments.ACHIEVEMENTS)
                .whereEqualTo("stale", true)
                .limit(limit)
                .get())
        .getDocuments()
        .stream()
        .map(doc -> new UserId(doc.getId()))
        .toList();
  }

  @Override
  public boolean achievementsReleased() {
    return await(release().get()).exists();
  }

  @Override
  public void releaseAchievements() {
    List<String> ids =
        await(firestore.collection(UserDocuments.COLLECTION).get()).getDocuments().stream()
            .map(DocumentSnapshot::getId)
            .toList();
    for (int from = 0; from < ids.size(); from += 500) {
      WriteBatch batch = firestore.batch();
      ids.subList(from, Math.min(from + 500, ids.size()))
          .forEach(
              id ->
                  batch.set(
                      achievements(new UserId(id)),
                      Map.of("user_id", id, "stale", true, "backfill", true),
                      SetOptions.merge()));
      await(batch.commit());
    }
    await(release().set(Map.of("released_at", timestamp(clock.instant()), "users", ids.size())));
  }

  private DocumentReference achievements(UserId userId) {
    return firestore.collection(AchievementDocuments.ACHIEVEMENTS).document(userId.value());
  }

  private DocumentReference release() {
    return firestore
        .collection(AchievementDocuments.RELEASES)
        .document(AchievementDocuments.RELEASE);
  }

  @Override
  public <T> T inTransaction(Function<SubstitutionTransaction, T> work) {
    List<Notification> committed = new ArrayList<>();
    List<NeededTask> needed = new ArrayList<>();
    T result =
        await(
            firestore.runTransaction(
                tx -> {
                  committed.clear();
                  needed.clear();
                  FirestoreTransaction transaction = new FirestoreTransaction(tx, committed);
                  T value = work.apply(transaction);
                  if (neededEnabled) {
                    for (NeededTask task :
                        NeededTask.of(
                            transaction.read,
                            transaction.saved,
                            transaction.announced,
                            clock.instant())) {
                      tx.set(
                          firestore.collection(NeededTaskDocuments.COLLECTION).document(task.id()),
                          NeededTaskDocuments.fields(task));
                      needed.add(task);
                    }
                  }
                  return value;
                }));
    dispatcher.dispatch(List.copyOf(committed));
    if (!needed.isEmpty()) {
      broadcast.ifAvailable(b -> b.afterCommit(List.copyOf(needed)));
    }
    return result;
  }

  private static String acceptances(String leaveId) {
    return "leave_" + leaveId + "_accepted";
  }

  private DocumentReference substitution(SubstitutionId id) {
    return firestore.collection(SUBSTITUTIONS).document(id.value());
  }

  private static DocumentReference details(DocumentReference substitution) {
    return substitution.collection(PRIVATE).document(DETAILS);
  }

  private final class FirestoreTransaction implements SubstitutionTransaction {

    private final Transaction tx;
    private final List<Notification> notifications;

    private final Map<SubstitutionId, Substitution> read = new HashMap<>();

    private final List<Substitution> saved = new ArrayList<>();

    private final List<Substitution> announced = new ArrayList<>();

    FirestoreTransaction(Transaction tx, List<Notification> notifications) {
      this.tx = tx;
      this.notifications = notifications;
    }

    @Override
    public Optional<IdempotencyKey> idempotencyKey(String id) {
      DocumentSnapshot doc = await(tx.get(firestore.collection(IDEMPOTENCY_KEYS).document(id)));
      return doc.exists()
          ? Optional.of(SubstitutionDocuments.idempotencyKey(doc))
          : Optional.empty();
    }

    @Override
    public Optional<LeaveKey> leaveKey(String id) {
      DocumentSnapshot doc = await(tx.get(firestore.collection(IDEMPOTENCY_KEYS).document(id)));
      return doc.exists() ? Optional.of(SubstitutionDocuments.leaveKey(doc)) : Optional.empty();
    }

    @Override
    public void save(LeaveKey key) {
      tx.set(
          firestore.collection(IDEMPOTENCY_KEYS).document(key.id()),
          SubstitutionDocuments.fields(key));
    }

    @Override
    public Set<String> acceptancesAnnounced(String leaveId) {
      DocumentSnapshot doc =
          await(tx.get(firestore.collection(IDEMPOTENCY_KEYS).document(acceptances(leaveId))));
      @SuppressWarnings("unchecked")
      List<String> announced = doc.exists() ? (List<String>) doc.get("announced") : null;
      return announced == null ? Set.of() : Set.copyOf(announced);
    }

    @Override
    public void saveAcceptancesAnnounced(String leaveId, Set<String> lessons, Instant expiresAt) {
      tx.set(
          firestore.collection(IDEMPOTENCY_KEYS).document(acceptances(leaveId)),
          Map.of(
              "announced", lessons.stream().sorted().toList(),
              "expires_at", timestamp(expiresAt)));
    }

    @Override
    public Optional<Substitution> substitution(SubstitutionId id) {
      DocumentReference ref = FirestoreSubstitutionStore.this.substitution(id);
      DocumentSnapshot doc = await(tx.get(ref));
      if (!doc.exists()) {
        return Optional.empty();
      }
      Substitution s = SubstitutionDocuments.substitution(doc, await(tx.get(details(ref))));
      read.putIfAbsent(id, s);
      return Optional.of(s);
    }

    @Override
    public Optional<Teacher> teacher(UserId id) {
      DocumentSnapshot doc =
          await(tx.get(firestore.collection(UserDocuments.COLLECTION).document(id.value())));
      String role = doc.getString(UserDocuments.ROLE);
      if (!doc.exists()
          || doc.getString(UserDocuments.NAME) == null
          || !("TEACHER".equals(role) || "ADMIN".equals(role))) {
        return Optional.empty();
      }
      Long count = doc.getLong(UserDocuments.ACTIVE_SCHEDULE_COUNT);
      return Optional.of(
          new Teacher(
              id,
              doc.getString(UserDocuments.NAME),
              Role.valueOf(role),
              Boolean.TRUE.equals(doc.getBoolean(UserDocuments.IS_ACTIVE)),
              count == null ? 0 : count));
    }

    @Override
    public ScheduleLock scheduleLock(ScheduleLock empty) {
      DocumentSnapshot doc = await(tx.get(firestore.collection(LOCKS).document(empty.id())));
      return doc.exists() ? SubstitutionDocuments.lock(doc) : empty;
    }

    @Override
    public void save(Substitution s) {
      DocumentReference ref = FirestoreSubstitutionStore.this.substitution(s.id());
      tx.set(ref, SubstitutionDocuments.fields(s, clock.getZone()));
      tx.set(details(ref), SubstitutionDocuments.details(s));
      saved.add(s);
    }

    @Override
    public void add(SubstitutionEvent event) {
      tx.set(
          FirestoreSubstitutionStore.this
              .substitution(event.substitutionId())
              .collection(EVENTS)
              .document(),
          SubstitutionDocuments.fields(event));
    }

    @Override
    public void add(SubstitutionId substitutionId, Release release) {
      tx.set(
          FirestoreSubstitutionStore.this
              .substitution(substitutionId)
              .collection(RELEASES)
              .document(),
          SubstitutionDocuments.fields(release));
    }

    @Override
    public void save(ScheduleLock lock) {
      tx.set(
          firestore.collection(LOCKS).document(lock.id()),
          SubstitutionDocuments.fields(lock, clock.instant()));
    }

    @Override
    public void save(IdempotencyKey key) {
      tx.set(
          firestore.collection(IDEMPOTENCY_KEYS).document(key.id()),
          SubstitutionDocuments.fields(key));
    }

    @Override
    public List<UserId> activeAdmins() {
      return await(
              tx.get(
                  firestore
                      .collection(UserDocuments.COLLECTION)
                      .whereEqualTo(UserDocuments.ROLE, "ADMIN")
                      .whereEqualTo(UserDocuments.IS_ACTIVE, true)))
          .getDocuments()
          .stream()
          .map(doc -> new UserId(doc.getId()))
          .toList();
    }

    @Override
    public Set<String> existingNotifications(Collection<String> ids) {
      if (ids.isEmpty()) {
        return Set.of();
      }
      return await(
              tx.getAll(
                  ids.stream()
                      .map(
                          id ->
                              firestore
                                  .collection(NotificationDocuments.NOTIFICATIONS)
                                  .document(id))
                      .toArray(DocumentReference[]::new)))
          .stream()
          .filter(DocumentSnapshot::exists)
          .map(DocumentSnapshot::getId)
          .collect(Collectors.toSet());
    }

    @Override
    public void add(Notification notification) {
      tx.set(
          firestore.collection(NotificationDocuments.NOTIFICATIONS).document(notification.id()),
          NotificationDocuments.fields(notification));
      notifications.add(notification);
    }

    @Override
    public UserAchievements achievements(UserId userId) {
      return AchievementDocuments.achievements(
          userId, await(tx.get(FirestoreSubstitutionStore.this.achievements(userId))));
    }

    @Override
    public List<Substitution> completedOf(UserId participant) {
      return completed(await(tx.get(participating(participant))).getDocuments());
    }

    @Override
    public void save(UserAchievements achievements) {
      tx.set(
          FirestoreSubstitutionStore.this.achievements(achievements.userId()),
          AchievementDocuments.fields(achievements));
    }

    @Override
    public void leftWithoutSubstitute(List<Substitution> lessons) {
      announced.addAll(lessons);
    }

    @Override
    public void done(NeededTask task) {
      tx.delete(firestore.collection(NeededTaskDocuments.COLLECTION).document(task.id()));
    }

    @Override
    public void markAchievementsStale(UserId userId) {
      tx.set(
          FirestoreSubstitutionStore.this.achievements(userId),
          Map.of("user_id", userId.value(), "stale", true),
          SetOptions.merge());
    }
  }
}
