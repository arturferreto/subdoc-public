package com.arturferreto.subdoc.achievement.application;

import com.arturferreto.subdoc.achievement.domain.AchievementCode;
import com.arturferreto.subdoc.achievement.domain.UserAchievements;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import com.arturferreto.subdoc.shared.domain.DomainException;
import com.arturferreto.subdoc.shared.domain.FieldErrorCode;
import com.arturferreto.subdoc.shared.domain.FieldViolation;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore;
import java.util.ArrayList;
import java.util.List;

public class CelebrateAchievements {

  private final SubstitutionStore store;

  public CelebrateAchievements(SubstitutionStore store) {
    this.store = store;
  }

  public void celebrate(CurrentUser actor, List<String> codes) {
    List<AchievementCode> shown = parse(codes);
    store.inTransaction(
        tx -> {
          UserAchievements stored = tx.achievements(actor.id());
          UserAchievements next = stored.celebrated(shown);
          if (!next.equals(stored)) {
            tx.save(next);
          }
          return null;
        });
  }

  private static List<AchievementCode> parse(List<String> codes) {
    if (codes == null || codes.isEmpty()) {
      throw DomainException.invalid("codes", FieldErrorCode.REQUIRED, "codes is required");
    }
    if (codes.size() > AchievementCode.values().length) {
      throw DomainException.invalid("codes", FieldErrorCode.INVALID_VALUE, "At most 14 codes");
    }
    List<AchievementCode> parsed = new ArrayList<>();
    List<FieldViolation> violations = new ArrayList<>();
    for (int i = 0; i < codes.size(); i++) {
      try {
        parsed.add(AchievementCode.valueOf(String.valueOf(codes.get(i))));
      } catch (IllegalArgumentException e) {
        violations.add(
            new FieldViolation(
                "codes[" + i + "]", FieldErrorCode.INVALID_VALUE, "Not an achievement code"));
      }
    }
    if (!violations.isEmpty()) {
      throw DomainException.invalid(violations);
    }
    return parsed;
  }
}
