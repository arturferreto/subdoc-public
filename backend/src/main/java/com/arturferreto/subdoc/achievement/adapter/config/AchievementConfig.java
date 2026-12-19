package com.arturferreto.subdoc.achievement.adapter.config;

import com.arturferreto.subdoc.achievement.application.CelebrateAchievements;
import com.arturferreto.subdoc.achievement.application.EvaluateAchievements;
import com.arturferreto.subdoc.achievement.application.GetMyAchievements;
import com.arturferreto.subdoc.substitution.application.port.SubstitutionStore;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class AchievementConfig {

  @Bean
  EvaluateAchievements evaluateAchievements(SubstitutionStore store, Clock clock) {
    return new EvaluateAchievements(store, clock);
  }

  @Bean
  GetMyAchievements getMyAchievements(SubstitutionStore store, Clock clock) {
    return new GetMyAchievements(store, clock);
  }

  @Bean
  CelebrateAchievements celebrateAchievements(SubstitutionStore store) {
    return new CelebrateAchievements(store);
  }
}
