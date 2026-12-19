package com.arturferreto.subdoc.achievement.application;

import com.arturferreto.subdoc.achievement.domain.AchievementRules;
import com.arturferreto.subdoc.achievement.domain.AchievementRules.Tally;
import com.arturferreto.subdoc.achievement.domain.UserAchievements;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore;
import java.time.Clock;
import java.util.List;

public class GetMyAchievements {

  public record View(UserAchievements stored, Tally tally) {}

  private final SubstitutionStore store;
  private final Clock clock;

  public GetMyAchievements(SubstitutionStore store, Clock clock) {
    this.store = store;
    this.clock = clock;
  }

  public View get(CurrentUser actor) {
    return new View(
        store.findAchievements(actor.id()),
        AchievementRules.tally(
            actor.id(), store.findCompletedOf(actor.id()), s -> List.of(), clock.getZone()));
  }
}
