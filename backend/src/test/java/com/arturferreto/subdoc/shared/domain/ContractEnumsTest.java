package com.arturferreto.subdoc.shared.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.arturferreto.subdoc.academic.domain.CalendarEventType;
import com.arturferreto.subdoc.academic.domain.Shift;
import com.arturferreto.subdoc.achievement.domain.AchievementCode;
import com.arturferreto.subdoc.achievement.domain.AchievementLevel;
import com.arturferreto.subdoc.notification.domain.NotificationType;
import com.arturferreto.subdoc.substitution.application.LeaveLessonOutcome;
import com.arturferreto.subdoc.substitution.domain.LeaveLessonDrop;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

class ContractEnumsTest {

  private static final Path CONTRACT = Path.of("..", "contracts", "openapi.yaml");

  @Test
  void problemCodesMatchTheContract() throws Exception {
    assertThat(names(ProblemCode.values()))
        .containsExactlyElementsOf(enumAfter("\n    ProblemCode:\n"));
  }

  @Test
  void fieldErrorCodesMatchTheContract() throws Exception {
    assertThat(names(FieldErrorCode.values()))
        .containsExactlyElementsOf(enumAfter("\n    FieldError:\n"));
  }

  @Test
  void academicEnumsMatchTheContract() throws Exception {
    assertThat(names(Shift.values())).containsExactlyElementsOf(enumAfter("\n    Shift:"));
    assertThat(names(CalendarEventType.values()))
        .containsExactlyElementsOf(enumAfter("\n    CalendarEventType:"));
  }

  @Test
  void notificationTypesMatchTheContract() throws Exception {
    assertThat(names(NotificationType.values()))
        .containsExactlyElementsOf(enumAfter("\n    NotificationType:\n"));
  }

  @Test
  void achievementEnumsMatchTheContract() throws Exception {
    assertThat(names(AchievementCode.values()))
        .containsExactlyElementsOf(enumAfter("\n    AchievementCode:\n"));
    assertThat(names(AchievementLevel.values()))
        .containsExactlyElementsOf(enumAfter("\n    AchievementLevel:"));
  }

  @Test
  void leaveEnumsMatchTheContract() throws Exception {
    assertThat(names(LeaveLessonOutcome.values()))
        .containsExactlyElementsOf(enumAfter("\n    LeaveLessonOutcome:"));
    assertThat(names(LeaveLessonDrop.values()))
        .containsExactlyElementsOf(enumAfter("\n    LeaveLessonDrop:"));
  }

  private static List<String> enumAfter(String schemaHeader) throws Exception {
    String contract = Files.readString(CONTRACT).replace("\r\n", "\n");
    int start = contract.indexOf(schemaHeader);
    assertThat(start).as(schemaHeader.strip()).isNotNegative();
    Matcher matcher = Pattern.compile("enum:\\s*\\[([^\\]]*)]").matcher(contract);
    assertThat(matcher.find(start)).isTrue();
    return Arrays.stream(matcher.group(1).split(",")).map(String::strip).toList();
  }

  private static List<String> names(Enum<?>[] values) {
    return Arrays.stream(values).map(Enum::name).toList();
  }
}
