package com.arturferreto.subdoc.platform.firebase;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.cloud.firestore.Firestore;
import com.google.firebase.FirebaseApp;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.SpringProperties;

class FirebaseConfigTest {

  private final ApplicationContextRunner runner =
      new ApplicationContextRunner()
          .withUserConfiguration(FirebaseConfig.class)
          .withBean(FirebaseProperties.class, () -> new FirebaseProperties("demo-subdoc"));

  @Test
  void prodRefusesToStartWithTheFirestoreEmulatorVariable() {
    runner
        .withInitializer(context -> context.getEnvironment().setActiveProfiles("prod"))
        .withPropertyValues("FIRESTORE_EMULATOR_HOST=127.0.0.1:8085")
        .run(
            context ->
                assertThat(context)
                    .hasFailed()
                    .getFailure()
                    .rootCause()
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("must not be set with the prod profile"));
  }

  @Test
  void prodRefusesToStartWithTheAuthEmulatorVariable() {
    runner
        .withInitializer(context -> context.getEnvironment().setActiveProfiles("prod"))
        .withPropertyValues("FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099")
        .run(
            context ->
                assertThat(context)
                    .hasFailed()
                    .getFailure()
                    .rootCause()
                    .isInstanceOf(IllegalStateException.class));
  }

  @Test
  void cdsTrainingRunStartsTheProdConfigurationWithPlaceholderEmulators() {
    SpringProperties.setProperty(FirebaseConfig.CONTEXT_EXIT_PROPERTY, "onRefresh");
    try {
      runner
          .withInitializer(context -> context.getEnvironment().setActiveProfiles("prod", "cds"))
          .withPropertyValues(
              "FIRESTORE_EMULATOR_HOST=localhost:1", "FIREBASE_AUTH_EMULATOR_HOST=localhost:1")
          .run(context -> assertThat(context).hasNotFailed().hasSingleBean(FirebaseApp.class));
    } finally {
      SpringProperties.setProperty(FirebaseConfig.CONTEXT_EXIT_PROPERTY, null);
    }
  }

  @Test
  void contextExitAsAnApplicationPropertyDoesNotLiftTheProdGuard() {
    runner
        .withInitializer(context -> context.getEnvironment().setActiveProfiles("prod", "cds"))
        .withPropertyValues(
            "spring.context.exit=onRefresh",
            "SPRING_CONTEXT_EXIT=onRefresh",
            "FIRESTORE_EMULATOR_HOST=localhost:1",
            "FIREBASE_AUTH_EMULATOR_HOST=localhost:1")
        .run(
            context ->
                assertThat(context)
                    .hasFailed()
                    .getFailure()
                    .rootCause()
                    .isInstanceOf(IllegalStateException.class));
  }

  @Test
  void cdsProfileAloneDoesNotLiftTheProdGuard() {
    runner
        .withInitializer(context -> context.getEnvironment().setActiveProfiles("prod", "cds"))
        .withPropertyValues("FIRESTORE_EMULATOR_HOST=127.0.0.1:8085")
        .run(
            context ->
                assertThat(context)
                    .hasFailed()
                    .getFailure()
                    .rootCause()
                    .isInstanceOf(IllegalStateException.class));
  }

  @Test
  void localProfileStartsAgainstTheEmulatorsWithoutGoogleCredentials() {
    runner
        .withInitializer(context -> context.getEnvironment().setActiveProfiles("local"))
        .withPropertyValues(
            "FIRESTORE_EMULATOR_HOST=127.0.0.1:8085", "FIREBASE_AUTH_EMULATOR_HOST=127.0.0.1:9099")
        .run(
            context -> {
              assertThat(context).hasNotFailed().hasSingleBean(Firestore.class);
              assertThat(context.getBean(FirebaseApp.class).getOptions().getProjectId())
                  .isEqualTo("demo-subdoc");
            });
  }
}
