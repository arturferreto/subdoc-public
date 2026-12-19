package com.arturferreto.subdoc.platform.config;

import java.time.Clock;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class TimeConfig {

  @Bean
  Clock clock(@Value("${app.time-zone}") ZoneId zone) {
    return Clock.system(zone);
  }
}
