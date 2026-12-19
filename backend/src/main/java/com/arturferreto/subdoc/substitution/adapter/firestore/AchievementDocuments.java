package com.arturferreto.subdoc.substitution.adapter.firestore;

import static com.arturferreto.subdoc.platform.firebase.FirestoreCalls.instant;
import static com.arturferreto.subdoc.platform.firebase.FirestoreCalls.timestamp;

import com.arturferreto.subdoc.academic.domain.LocalTimeRange;
import com.arturferreto.subdoc.achievement.domain.AchievementCode;
import com.arturferreto.subdoc.achievement.domain.UnlockingLesson;
import com.arturferreto.subdoc.achievement.domain.UserAchievements;
import com.arturferreto.subdoc.achievement.domain.UserAchievements.Unlocked;
import com.arturferreto.subdoc.identity.domain.UserId;
import com.arturferreto.subdoc.substitution.domain.SubstitutionId;
import com.google.cloud.Timestamp;
import com.google.cloud.firestore.DocumentSnapshot;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;

final class AchievementDocuments {

  static final String ACHIEVEMENTS = "achievements";
  static final String RELEASES = "achievement_releases";
  static final String RELEASE = "v1";

  private AchievementDocuments() {}

  static Map<String, Object> fields(UserAchievements achievements) {
    Map<String, Object> unlocked = new HashMap<>();
    achievements.unlocked().forEach((code, each) -> unlocked.put(code.name(), fields(each)));
    Map<String, Object> doc = new HashMap<>();
    doc.put("user_id", achievements.userId().value());
    doc.put("unlocked", unlocked);
    doc.put("stale", achievements.stale());
    doc.put("backfill", achievements.backfill());
    return doc;
  }

  private static Map<String, Object> fields(Unlocked unlocked) {
    UnlockingLesson lesson = unlocked.lesson();
    Map<String, Object> map = new HashMap<>();
    map.put("unlocked_at", timestamp(unlocked.at()));
    map.put("from_history", unlocked.fromHistory());
    map.put("celebrated", unlocked.celebrated());
    map.put("substitution_id", lesson.substitutionId().value());
    map.put("date", lesson.date().toString());
    map.put("start_time", lesson.range().start().toString());
    map.put("end_time", lesson.range().end().toString());
    map.put("subject_name", lesson.subjectName());
    map.put("class_name", lesson.className());
    return map;
  }

  @SuppressWarnings("unchecked")
  static UserAchievements achievements(UserId userId, DocumentSnapshot doc) {
    if (!doc.exists()) {
      return UserAchievements.none(userId);
    }
    Map<AchievementCode, Unlocked> unlocked = new EnumMap<>(AchievementCode.class);
    Map<String, Map<String, Object>> stored =
        (Map<String, Map<String, Object>>) doc.get("unlocked");
    if (stored != null) {
      stored.forEach((code, map) -> unlocked.put(AchievementCode.valueOf(code), unlocked(map)));
    }
    return new UserAchievements(
        userId,
        unlocked,
        Boolean.TRUE.equals(doc.getBoolean("stale")),
        Boolean.TRUE.equals(doc.getBoolean("backfill")));
  }

  private static Unlocked unlocked(Map<String, Object> map) {
    return new Unlocked(
        instant((Timestamp) map.get("unlocked_at")),
        new UnlockingLesson(
            new SubstitutionId((String) map.get("substitution_id")),
            LocalDate.parse((String) map.get("date")),
            new LocalTimeRange(
                LocalTime.parse((String) map.get("start_time")),
                LocalTime.parse((String) map.get("end_time"))),
            (String) map.get("subject_name"),
            (String) map.get("class_name")),
        Boolean.TRUE.equals(map.get("from_history")),
        Boolean.TRUE.equals(map.get("celebrated")));
  }
}
