package com.arturferreto.subdoc.identity;

import static org.assertj.core.api.Assertions.assertThat;

import com.arturferreto.subdoc.SubdocApiApplication;
import com.arturferreto.subdoc.identity.application.port.IdentityStore;
import com.arturferreto.subdoc.identity.domain.Role;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.support.FirebaseEmulators;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.web.context.WebApplicationContext;

class BootstrapEmulatorIT {

  private final FirebaseEmulators emulators = new FirebaseEmulators();

  @BeforeEach
  void clearDatabase() {
    emulators.clearFirestore();
  }

  @Test
  void theJobStartsWithoutAWebServerAndCreatesTheFirstAdmin() {
    try (ConfigurableApplicationContext job =
        new SpringApplicationBuilder(SubdocApiApplication.class)
            .profiles("local", "bootstrap")
            .run(
                "--app.bootstrap.admin-email=Direcao@School.Example",
                "--app.bootstrap.admin-name=Direção")) {
      IdentityStore store = job.getBean(IdentityStore.class);
      UserId admin = store.findUserIdByEmail("direcao@school.example").orElseThrow();

      assertThat(job).isNotInstanceOf(WebApplicationContext.class);
      assertThat(store.findUser(admin).orElseThrow().role()).isEqualTo(Role.ADMIN);
    }
  }
}
