package com.arturferreto.subdoc.substitution.application;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Future;
import java.util.function.IntFunction;
import java.util.function.IntPredicate;
import java.util.function.Supplier;

final class LeaveLanes {

  private LeaveLanes() {}

  @SuppressWarnings("unchecked")
  static <T> List<T> run(
      Supplier<ExecutorService> executors, List<?> dates, IntPredicate last, IntFunction<T> work) {
    Object[] results = new Object[dates.size()];
    Map<Object, List<Integer>> byDate = new LinkedHashMap<>();
    List<Integer> after = new ArrayList<>();
    for (int i = 0; i < results.length; i++) {
      if (last.test(i)) {
        after.add(i);
      } else {
        byDate.computeIfAbsent(dates.get(i), date -> new ArrayList<>()).add(i);
      }
    }
    try (ExecutorService executor = executors.get()) {
      List<Future<?>> lanes = new ArrayList<>();
      for (List<Integer> lane : byDate.values()) {
        lanes.add(executor.submit(() -> lane.forEach(i -> results[i] = work.apply(i))));
      }
      for (Future<?> lane : lanes) {
        lane.get();
      }
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    } catch (ExecutionException e) {
      throw new IllegalStateException(e.getCause());
    }
    after.forEach(i -> results[i] = work.apply(i));
    return (List<T>) Arrays.asList(results);
  }
}
