package com.arturferreto.subdoc.platform.firebase;

import com.google.auth.oauth2.AccessToken;
import com.google.auth.oauth2.GoogleCredentials;
import com.google.cloud.firestore.Firestore;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.cloud.FirestoreClient;
import java.io.IOException;
import java.util.Date;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.SpringProperties;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.util.StringUtils;

@Configuration(proxyBeanMethods = false)
class FirebaseConfig {

  private static final Logger log = LoggerFactory.getLogger(FirebaseConfig.class);

  static final String CONTEXT_EXIT_PROPERTY = "spring.context.exit";

  @Bean(destroyMethod = "delete")
  FirebaseApp firebaseApp(FirebaseProperties properties, Environment environment)
      throws IOException {
    FirebaseEmulators emulators = FirebaseEmulators.from(environment);
    if (emulators.enabled()
        && environment.acceptsProfiles(Profiles.of("prod"))
        && !isCdsTrainingRun(environment)) {
      throw new IllegalStateException(
          "Firebase emulator variables must not be set with the prod profile");
    }

    FirebaseOptions.Builder options = FirebaseOptions.builder();
    if (StringUtils.hasText(properties.projectId())) {
      options.setProjectId(properties.projectId());
    }
    if (emulators.enabled()) {
      log.info(
          "Using Firebase emulators (firestore={}, auth={})",
          emulators.firestoreHost(),
          emulators.authHost());
      options.setCredentials(emulatorCredentials());
    } else {
      options.setCredentials(GoogleCredentials.getApplicationDefault());
    }
    return FirebaseApp.initializeApp(options.build(), "subdoc-" + UUID.randomUUID());
  }

  @Bean(destroyMethod = "")
  Firestore firestore(FirebaseApp firebaseApp) {
    return FirestoreClient.getFirestore(firebaseApp);
  }

  @Bean(destroyMethod = "")
  FirebaseAuth firebaseAuth(FirebaseApp firebaseApp) {
    return FirebaseAuth.getInstance(firebaseApp);
  }

  private static boolean isCdsTrainingRun(Environment environment) {
    return environment.acceptsProfiles(Profiles.of("cds"))
        && "onRefresh".equalsIgnoreCase(SpringProperties.getProperty(CONTEXT_EXIT_PROPERTY));
  }

  private static GoogleCredentials emulatorCredentials() {
    return GoogleCredentials.create(new AccessToken("owner", new Date(Long.MAX_VALUE)));
  }
}
