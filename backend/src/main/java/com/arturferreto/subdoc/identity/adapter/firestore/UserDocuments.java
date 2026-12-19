package com.arturferreto.subdoc.identity.adapter.firestore;

public final class UserDocuments {

  public static final String COLLECTION = "users";
  public static final String IS_ACTIVE = "is_active";
  public static final String NAME = "name";
  public static final String EMAIL = "email";
  public static final String PHOTO_URL = "photo_url";
  public static final String ROLE = "role";
  public static final String ACTIVE_SCHEDULE_COUNT = "active_schedule_count";

  public static final String DIRECTORY = "teacher_directory";
  public static final String HAS_SCHEDULE = "has_schedule";
  public static final String CAN_SUBSTITUTE = "can_substitute";

  private UserDocuments() {}
}
