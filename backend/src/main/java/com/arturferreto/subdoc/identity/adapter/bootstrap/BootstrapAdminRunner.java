package com.arturferreto.subdoc.identity.adapter.bootstrap;

import com.arturferreto.subdoc.identity.application.BootstrapFirstAdmin;
import com.arturferreto.subdoc.identity.application.BootstrapFirstAdmin.Outcome;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
@Profile("bootstrap")
class BootstrapAdminRunner implements ApplicationRunner {

  private static final Logger log = LoggerFactory.getLogger(BootstrapAdminRunner.class);

  private final BootstrapFirstAdmin bootstrap;
  private final String email;
  private final String name;

  BootstrapAdminRunner(
      BootstrapFirstAdmin bootstrap,
      @Value("${app.bootstrap.admin-email}") String email,
      @Value("${app.bootstrap.admin-name}") String name) {
    this.bootstrap = bootstrap;
    this.email = email;
    this.name = name;
  }

  @Override
  public void run(ApplicationArguments args) {
    if (!StringUtils.hasText(email) || !StringUtils.hasText(name)) {
      throw new IllegalStateException("Set BOOTSTRAP_ADMIN_EMAIL and BOOTSTRAP_ADMIN_NAME");
    }
    Outcome outcome = bootstrap.run(email, name);
    switch (outcome) {
      case CREATED -> log.info("Bootstrap: the first ADMIN was created");
      case PROMOTED -> log.info("Bootstrap: the authorized user became the first ADMIN");
      case SKIPPED -> log.info("Bootstrap: there is already an active ADMIN; nothing changed");
    }
  }
}
