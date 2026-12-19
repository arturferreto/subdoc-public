package com.arturferreto.subdoc.substitution.application.port;

import com.arturferreto.subdoc.achievement.domain.UserAchievements;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.maintenance.domain.MaintenanceTask;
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
import java.time.LocalTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

public interface SubstitutionStore {

  SubstitutionId newSubstitutionId();

  Optional<Substitution> find(SubstitutionId id);

  List<Substitution> findWithoutJustification(Collection<SubstitutionId> ids);

  Optional<SubstitutionTransaction.IdempotencyKey> findIdempotencyKey(String id);

  Optional<Release> findLastRelease(Substitution substitution);

  List<Substitution> findOpenFrom(LocalDate from);

  List<Substitution> findOpenOf(UserId participant);

  enum HistoryField {
    LEAVE,
    PARTICIPANT,
    CLASS,
    SUBJECT,
    COURSE,
    REVIEW_REQUIRED,
    TYPE
  }

  record HistoryFilter(HistoryField field, String value) {}

  List<SubstitutionSummary> findLeaveLessons(String leaveId);

  record HistoryPosition(LocalDate date, LocalTime startTime, SubstitutionId id) {

    public static HistoryPosition of(SubstitutionSummary item) {
      return new HistoryPosition(item.date(), item.range().start(), item.id());
    }
  }

  List<SubstitutionSummary> history(
      HistoryFilter filter, LocalDate from, LocalDate to, HistoryPosition after, int limit);

  void save(MaintenanceTask task);

  record Member(
      UserId id, String name, String email, String photoUrl, Role role, long activeScheduleCount) {}

  List<Member> activeMembers();

  List<ScheduleLock> findLocks(Collection<ScheduleLock> empties);

  Map<UserId, String> teacherNames(Collection<UserId> ids);

  record ExportRow(Substitution substitution, String origin) {}

  List<ExportRow> findForExport(List<SubstitutionId> ids);

  List<SubstitutionSummary> findWithStatus(Set<SubstitutionStatus> statuses);

  List<SubstitutionId> findDueForCompletion(Instant now, int limit);

  List<SubstitutionId> findWithDependents();

  List<SubstitutionId> findConfirmedOn(LocalDate day);

  List<MaintenanceTask> findPendingTasks(Instant dueBy, int limit);

  List<NeededTask> findNeededTasks(Instant dueBy, int limit);

  List<Substitution> findCompletedOf(UserId participant);

  List<SubstitutionEvent> findEvents(SubstitutionId id);

  UserAchievements findAchievements(UserId userId);

  List<UserId> findStaleAchievements(int limit);

  boolean achievementsReleased();

  void releaseAchievements();

  <T> T inTransaction(Function<SubstitutionTransaction, T> work);
}
