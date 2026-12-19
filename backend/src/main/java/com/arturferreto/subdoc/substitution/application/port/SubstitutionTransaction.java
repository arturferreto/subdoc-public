package com.arturferreto.subdoc.substitution.application.port;

import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.achievement.domain.UserAchievements;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.notification.domain.Notification;
import com.arturferreto.subdoc.substitution.domain.LessonDrop;
import com.arturferreto.subdoc.substitution.domain.NeededTask;
import com.arturferreto.subdoc.substitution.domain.Release;
import com.arturferreto.subdoc.substitution.domain.ScheduleLock;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionEvent;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

public interface SubstitutionTransaction {

  record IdempotencyKey(
      String id,
      String requestHash,
      SubstitutionId substitutionId,
      Instant createdAt,
      Instant expiresAt,
      LessonDrop drop) {

    public IdempotencyKey {
      Objects.requireNonNull(id, "id");
      Objects.requireNonNull(requestHash, "requestHash");
      Objects.requireNonNull(substitutionId, "substitutionId");
      Objects.requireNonNull(createdAt, "createdAt");
      Objects.requireNonNull(expiresAt, "expiresAt");
    }
  }

  Optional<IdempotencyKey> idempotencyKey(String id);

  record LeaveKey(
      String id, String requestHash, Set<String> announced, Instant createdAt, Instant expiresAt) {

    public LeaveKey {
      Objects.requireNonNull(id, "id");
      Objects.requireNonNull(requestHash, "requestHash");
      announced = Set.copyOf(announced);
      Objects.requireNonNull(createdAt, "createdAt");
      Objects.requireNonNull(expiresAt, "expiresAt");
    }
  }

  Optional<LeaveKey> leaveKey(String id);

  void save(LeaveKey key);

  Set<String> acceptancesAnnounced(String leaveId);

  void saveAcceptancesAnnounced(String leaveId, Set<String> lessons, Instant expiresAt);

  Optional<Substitution> substitution(SubstitutionId id);

  Optional<Teacher> teacher(UserId id);

  ScheduleLock scheduleLock(ScheduleLock empty);

  void save(Substitution substitution);

  void add(SubstitutionEvent event);

  void add(SubstitutionId substitutionId, Release release);

  void save(ScheduleLock lock);

  void save(IdempotencyKey key);

  List<UserId> activeAdmins();

  void add(Notification notification);

  Set<String> existingNotifications(Collection<String> ids);

  UserAchievements achievements(UserId userId);

  List<Substitution> completedOf(UserId participant);

  void save(UserAchievements achievements);

  void markAchievementsStale(UserId userId);

  void leftWithoutSubstitute(List<Substitution> lessons);

  void done(NeededTask task);
}
