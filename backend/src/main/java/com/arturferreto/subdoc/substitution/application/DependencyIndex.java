package com.arturferreto.subdoc.substitution.application;

import com.arturferreto.subdoc.academic.domain.LocalTimeRange;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionTransaction;
import com.arturferreto.subdoc.substitution.domain.DependentRef;
import com.arturferreto.subdoc.substitution.domain.LockEntry;
import com.arturferreto.subdoc.substitution.domain.Person;
import com.arturferreto.subdoc.substitution.domain.ScheduleLock;
import com.arturferreto.subdoc.substitution.domain.ScheduleSide;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import com.arturferreto.subdoc.substitution.domain.SubstitutionStatus;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

final class DependencyIndex {

  private DependencyIndex() {}

  record Writes(Substitution after, List<Substitution> swaps) {}

  static Writes of(
      SubstitutionTransaction tx,
      Substitution before,
      Substitution after,
      Collection<ScheduleLock> written) {
    if (written.isEmpty()) {
      return new Writes(after, List.of());
    }
    Map<SubstitutionId, List<LockEntry>> relying = new LinkedHashMap<>();
    Map<SubstitutionId, ScheduleSide> sides = new LinkedHashMap<>();
    for (ScheduleLock lock : written) {
      for (LockEntry entry : lock.entries()) {
        if (!entry.substitutionId().equals(after.id()) || entry.reliesOnId() == null) {
          continue;
        }
        relying.computeIfAbsent(entry.reliesOnId(), id -> new ArrayList<>()).add(entry);
        lock.entries().stream()
            .filter(other -> other.substitutionId().equals(entry.reliesOnId()))
            .filter(other -> other.range().overlaps(entry.range()))
            .findFirst()
            .ifPresent(other -> sides.put(entry.reliesOnId(), other.side()));
      }
    }
    Set<SubstitutionId> touched = new LinkedHashSet<>(relying.keySet());
    if (before != null) {
      touched.addAll(before.reliesOnIds());
    }
    List<Substitution> swaps = new ArrayList<>();
    for (SubstitutionId swapId : touched) {
      Optional<Substitution> swap = tx.substitution(swapId);
      if (swap.isEmpty()) {
        continue;
      }
      List<DependentRef> next = new ArrayList<>();
      swap.get().dependents().stream()
          .filter(ref -> !ref.substitutionId().equals(after.id()))
          .forEach(next::add);
      if (relying.containsKey(swapId)) {
        next.add(ref(after, relying.get(swapId), sides.getOrDefault(swapId, ScheduleSide.MAIN)));
      }
      if (!next.equals(swap.get().dependents())) {
        swaps.add(swap.get().withDependents(next));
      }
    }
    return new Writes(after.withReliance(List.copyOf(relying.keySet())), swaps);
  }

  static List<Substitution> restated(SubstitutionTransaction tx, Substitution after) {
    List<Substitution> swaps = new ArrayList<>();
    for (SubstitutionId swapId : after.reliesOnIds()) {
      tx.substitution(swapId)
          .ifPresent(
              swap -> {
                List<DependentRef> next =
                    swap.dependents().stream()
                        .map(
                            ref ->
                                ref.substitutionId().equals(after.id())
                                    ? ref.withStatus(after.status())
                                    : ref)
                        .toList();
                if (!next.equals(swap.dependents())) {
                  swaps.add(swap.withDependents(next));
                }
              });
    }
    return swaps;
  }

  static Substitution live(
      Substitution swap, Function<SubstitutionId, Optional<Substitution>> read) {
    if (swap.dependents().isEmpty()) {
      return swap;
    }
    List<DependentRef> live =
        swap.dependents().stream()
            .filter(
                ref ->
                    read.apply(ref.substitutionId())
                        .filter(dependent -> dependent.status() != SubstitutionStatus.CANCELLED)
                        .filter(dependent -> dependent.reliesOnIds().contains(swap.id()))
                        .isPresent())
            .toList();
    return live.size() == swap.dependents().size() ? swap : swap.withDependents(live);
  }

  private static DependentRef ref(Substitution s, List<LockEntry> entries, ScheduleSide side) {
    LockEntry first = entries.getFirst();
    Person teacher = first.teacherId().equals(s.requester().id()) ? s.requester() : s.substitute();
    LocalTimeRange range =
        new LocalTimeRange(
            entries.stream().map(e -> e.range().start()).min(Comparator.naturalOrder()).get(),
            entries.stream().map(e -> e.range().end()).max(Comparator.naturalOrder()).get());
    return new DependentRef(
        s.id(),
        teacher.id(),
        teacher.name(),
        s.requester().id(),
        s.requester().name(),
        s.substitute() == null ? null : s.substitute().id(),
        s.substitute() == null ? null : s.substitute().name(),
        s.dateOf(first),
        range,
        s.lesson().className(),
        s.status(),
        side);
  }
}
