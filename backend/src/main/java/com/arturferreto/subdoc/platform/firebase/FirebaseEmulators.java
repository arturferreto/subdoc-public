package com.arturferreto.subdoc.platform.firebase;

import org.springframework.core.env.Environment;

record FirebaseEmulators(String firestoreHost, String authHost) {

  static final String FIRESTORE_HOST_VARIABLE = "FIRESTORE_EMULATOR_HOST";
  static final String AUTH_HOST_VARIABLE = "FIREBASE_AUTH_EMULATOR_HOST";

  static FirebaseEmulators from(Environment environment) {
    return new FirebaseEmulators(
        environment.getProperty(FIRESTORE_HOST_VARIABLE),
        environment.getProperty(AUTH_HOST_VARIABLE));
  }

  boolean enabled() {
    return isSet(firestoreHost) || isSet(authHost);
  }

  private static boolean isSet(String value) {
    return value != null && !value.isBlank();
  }
}
