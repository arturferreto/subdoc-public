package com.arturferreto.subdoc.substitution.domain;

import com.arturferreto.subdoc.identity.domain.UserId;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

public record NeededTask(
    String id,
    List<SubstitutionId> substitutionIds,
    List<Long> versions,
    String leaveId,
    Set<UserId> excluded,
    Instant createdAt) {

  public NeededTask {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(createdAt, "createdAt");
    substitutionIds = List.copyOf(substitutionIds);
    versions = List.copyOf(versions);
    excluded = Set.copyOf(excluded);
    if (substitutionIds.isEmpty() || versions.size() != substitutionIds.size()) {
      throw new IllegalArgumentException("A task has its lessons, each with its version");
    }
  }

  public boolean sameWave(Substitution s) {
    int i = substitutionIds.indexOf(s.id());
    return i >= 0 && versions.get(i) == s.version();
  }

  public static List<NeededTask> of(
      Map<SubstitutionId, Substitution> read,
      Collection<Substitution> saved,
      Collection<Substitution> announced,
      Instant now) {
    Map<SubstitutionId, Substitution> last = new LinkedHashMap<>();
    saved.stream()
        .filter(s -> read.containsKey(s.id()) || s.leave() == null)
        .forEach(s -> last.put(s.id(), s));
    announced.forEach(s -> last.putIfAbsent(s.id(), s));
    Map<String, List<Substitution>> groups = new LinkedHashMap<>();
    for (Substitution after : last.values()) {
      Substitution before = read.get(after.id());
      boolean leftWithout =
          after.status() == SubstitutionStatus.PENDING_SUBSTITUTE
              && after.type() == SubstitutionType.ACTIVITY_APPLICATION
              && after.importJobId() == null
              && (before == null
                  ? after.version() == 1
                  : before.status() != SubstitutionStatus.PENDING_SUBSTITUTE);
      if (leftWithout) {
        String key = after.leave() == null ? "s_" + after.id().value() : "l_" + after.leave().id();
        groups.computeIfAbsent(key, k -> new ArrayList<>()).add(after);
      }
    }
    List<NeededTask> tasks = new ArrayList<>();
    for (List<Substitution> lessons : groups.values()) {
      Substitution first = lessons.getFirst();
      Set<UserId> excluded = new LinkedHashSet<>();
      for (Substitution after : lessons) {
        excluded.add(after.updatedById());
        Substitution before = read.get(after.id());
        if (before != null && before.substitute() != null) {
          excluded.add(before.substitute().id());
        }
      }
      tasks.add(
          new NeededTask(
              first.id().value() + "_" + first.version(),
              lessons.stream().map(Substitution::id).toList(),
              lessons.stream().map(Substitution::version).toList(),
              first.leave() == null ? null : first.leave().id(),
              excluded,
              now));
    }
    return tasks;
  }
}
