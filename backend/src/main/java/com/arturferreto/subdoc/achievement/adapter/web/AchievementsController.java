package com.arturferreto.subdoc.achievement.adapter.web;

import com.arturferreto.subdoc.achievement.application.CelebrateAchievements;
import com.arturferreto.subdoc.achievement.application.GetMyAchievements;
import com.arturferreto.subdoc.achievement.domain.AchievementCode;
import com.arturferreto.subdoc.achievement.domain.AchievementLevel;
import com.arturferreto.subdoc.achievement.domain.AchievementProgress;
import com.arturferreto.subdoc.achievement.domain.UnlockingLesson;
import com.arturferreto.subdoc.achievement.domain.UserAchievements.Unlocked;
import com.arturferreto.subdoc.identity.domain.CurrentUser;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class AchievementsController {

  record CelebratedRequest(List<String> codes) {}

  private final GetMyAchievements achievements;
  private final CelebrateAchievements celebrate;

  AchievementsController(GetMyAchievements achievements, CelebrateAchievements celebrate) {
    this.achievements = achievements;
    this.celebrate = celebrate;
  }

  @GetMapping("/v1/me/achievements")
  ResponseEntity<Map<String, Object>> mine(@AuthenticationPrincipal CurrentUser user) {
    GetMyAchievements.View view = achievements.get(user);
    List<Map<String, Object>> levels = new ArrayList<>();
    for (AchievementLevel level : AchievementLevel.values()) {
      Map<String, Object> item = new LinkedHashMap<>();
      item.put("level", level.name());
      item.put("min_periods", level.minPeriods());
      levels.add(item);
    }
    List<Map<String, Object>> items = new ArrayList<>();
    for (AchievementCode code : AchievementCode.values()) {
      Unlocked unlocked = view.stored().unlocked().get(code);
      AchievementProgress progress = view.tally().progress(code);
      Map<String, Object> item = new LinkedHashMap<>();
      item.put("code", code.name());
      item.put("unlocked_at", unlocked == null ? null : unlocked.at().toString());
      item.put("progress", progress == null ? null : progress(progress));
      item.put(
          "shifts_done",
          code == AchievementCode.ALL_SHIFTS
              ? view.tally().shifts().stream().map(Enum::name).toList()
              : null);
      item.put("unlocked_by", unlocked == null ? null : lesson(unlocked.lesson()));
      item.put("celebrated", unlocked != null && unlocked.celebrated());
      item.put("from_history", unlocked != null && unlocked.fromHistory());
      items.add(item);
    }
    AchievementLevel level = view.stored().level();
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("total_periods", view.tally().totalPeriods());
    body.put("level", level == null ? null : level.name());
    body.put("levels", levels);
    body.put("achievements", items);
    return ResponseEntity.ok(body);
  }

  @PostMapping("/v1/me/achievements/celebrated")
  ResponseEntity<Void> celebrated(
      @AuthenticationPrincipal CurrentUser user, @RequestBody CelebratedRequest body) {
    celebrate.celebrate(user, body.codes());
    return ResponseEntity.noContent().build();
  }

  private static Map<String, Object> progress(AchievementProgress progress) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("current", progress.current());
    body.put("target", progress.target());
    return body;
  }

  private static Map<String, Object> lesson(UnlockingLesson lesson) {
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("substitution_id", lesson.substitutionId().value());
    body.put("date", lesson.date().toString());
    body.put("start_time", lesson.range().start().toString());
    body.put("end_time", lesson.range().end().toString());
    body.put("subject_name", lesson.subjectName());
    body.put("class_name", lesson.className());
    return body;
  }
}
