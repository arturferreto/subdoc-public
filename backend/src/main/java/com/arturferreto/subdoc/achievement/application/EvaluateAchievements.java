package com.arturferreto.subdoc.achievement.application;

import com.arturferreto.subdoc.academic.domain.Teacher;
import com.arturferreto.subdoc.achievement.domain.AchievementCode;
import com.arturferreto.subdoc.achievement.domain.AchievementNotice;
import com.arturferreto.subdoc.achievement.domain.AchievementRules;
import com.arturferreto.subdoc.achievement.domain.AchievementRules.Tally;
import com.arturferreto.subdoc.achievement.domain.UserAchievements;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore;
import com.arturferreto.subdoc.substitution.domain.Substitution;
import com.arturferreto.subdoc.substitution.domain.SubstitutionEvent;
import java.time.Clock;
import java.time.Duration;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class EvaluateAchievements {

  public record Result(long evaluated, long unlocked) {}

  static final Duration BUDGET = Duration.ofSeconds(20);

  private static final int BATCH = 100;

  private static final Set<AchievementCode> FROM_EVENTS =
      EnumSet.of(
          AchievementCode.LIFESAVER, AchievementCode.LAST_MINUTE, AchievementCode.QUICK_RESPONSE);

  private static final Logger log = LoggerFactory.getLogger(EvaluateAchievements.class);

  private final SubstitutionStore store;
  private final Clock clock;

  public EvaluateAchievements(SubstitutionStore store, Clock clock) {
    this.store = store;
    this.clock = clock;
  }

  public Result run() {
    List<UserId> stale;
    try {
      if (!store.achievementsReleased()) {
        store.releaseAchievements();
      }
      stale = store.findStaleAchievements(BATCH);
    } catch (RuntimeException e) {
      log.error("Achievements not evaluated; the next tick tries again", e);
      return new Result(0, 0);
    }
    long deadline = System.nanoTime() + BUDGET.toNanos();
    long evaluated = 0;
    long unlocked = 0;
    for (UserId user : stale) {
      if (System.nanoTime() >= deadline) {
        break;
      }
      try {
        unlocked += evaluate(user);
        evaluated++;
      } catch (RuntimeException e) {
        log.error("Achievements of {} not evaluated", user.value(), e);
      }
    }
    return new Result(evaluated, unlocked);
  }

  long evaluate(UserId user) {
    return store.inTransaction(
        tx -> {
          UserAchievements stored = tx.achievements(user);
          List<Substitution> completed = tx.completedOf(user);
          boolean active = tx.teacher(user).map(Teacher::active).orElse(false);
          Function<Substitution, List<SubstitutionEvent>> events =
              stored.unlocked().keySet().containsAll(FROM_EVENTS)
                  ? s -> List.of()
                  : s -> store.findEvents(s.id());
          Tally tally = AchievementRules.tally(user, completed, events, clock.getZone());
          List<AchievementCode> fresh = stored.fresh(tally.reached());
          tx.save(stored.evaluated(tally.reached()));
          if (!fresh.isEmpty() && !stored.backfill() && active) {
            tx.add(AchievementNotice.of(user, fresh, tally, clock.instant(), clock.getZone()));
          }
          return (long) fresh.size();
        });
  }
}
