import CircleCheck from 'lucide-react-native/icons/circle-check';
import Lock from 'lucide-react-native/icons/lock';
import { useState } from 'react';
import { Pressable, ScrollView, StyleSheet, View } from 'react-native';

import { Shift } from '@/domain/enums';
import type { Achievement } from '@/domain/models/achievement';
import { AchievementBadge } from '@/presentation/achievements/AchievementBadge';
import { progressText } from '@/presentation/achievements/achievement-texts';
import { AppText, BottomSheet, ProgressBar } from '@/presentation/components';
import { formatCardDay, formatInstantDate } from '@/presentation/format/date-time';
import { shiftLabel, t } from '@/presentation/i18n';
import { theme } from '@/presentation/theme';

const texts = t.achievements;

export function AchievementSheet({
  achievement,
  onClose,
  onOpenSubstitution,
}: {
  achievement: Achievement | null;
  onClose: () => void;
  onOpenSubstitution: (id: string) => void;
}) {
  const [last, setLast] = useState(achievement);
  if (achievement && achievement !== last) setLast(achievement);
  const shown = achievement ?? last;
  return (
    <BottomSheet visible={achievement !== null} onClose={onClose} closeLabel={texts.close}>
      {shown ? (
        <ScrollView>
          <Detail achievement={shown} onOpen={onOpenSubstitution} />
        </ScrollView>
      ) : null}
    </BottomSheet>
  );
}

function Detail({
  achievement,
  onOpen,
}: {
  achievement: Achievement;
  onOpen: (id: string) => void;
}) {
  const { code, unlockedAt, progress, shiftsDone, unlockedBy } = achievement;
  const lesson = unlockedAt ? unlockedBy : null;
  return (
    <View style={styles.content}>
      <View style={styles.top}>
        <AchievementBadge code={code} unlocked={unlockedAt !== null} size={96} lockMark />
        <AppText variant="titleLg" accessibilityRole="header" style={styles.center}>
          {texts.names[code]}
        </AppText>
        {unlockedAt ? (
          <View style={[styles.pill, styles.pillUnlocked]}>
            <CircleCheck size={theme.size.icon.sm} color={theme.color.feedback.success.fg} />
            <AppText variant="labelSm" style={styles.unlockedText}>
              {texts.unlockedOn(formatInstantDate(unlockedAt))}
            </AppText>
          </View>
        ) : (
          <View style={[styles.pill, styles.pillLocked]}>
            <Lock size={theme.size.icon.sm} color={theme.color.text.secondary} />
            <AppText variant="labelSm" tone="secondary">
              {texts.locked}
            </AppText>
          </View>
        )}
      </View>
      {!unlockedAt && progress ? (
        <View style={styles.block}>
          <View style={styles.row}>
            <AppText variant="bodyStrong" style={styles.flex}>
              {progressText(achievement)}
            </AppText>
            <AppText variant="bodySm" tone="secondary">
              {texts.remaining(progress.target - progress.current)}
            </AppText>
          </View>
          <ProgressBar
            value={progress.current / progress.target}
            label={progressText(achievement)!}
          />
        </View>
      ) : null}
      {!unlockedAt && shiftsDone ? (
        <View style={styles.block}>
          {Object.values(Shift).map((shift) => {
            const done = shiftsDone.includes(shift);
            return (
              <View key={shift} style={styles.shift}>
                {done ? (
                  <CircleCheck size={theme.size.icon.md} color={theme.color.feedback.success.fg} />
                ) : (
                  <View style={styles.emptyCircle} />
                )}
                <AppText style={styles.flex}>{shiftLabel[shift]}</AppText>
                <AppText variant="bodySm" style={done ? styles.unlockedText : styles.missingText}>
                  {done ? texts.shiftDone : texts.shiftMissing}
                </AppText>
              </View>
            );
          })}
        </View>
      ) : null}
      <View style={styles.section}>
        <AppText variant="overline" tone="secondary">
          {texts.howTo}
        </AppText>
        <AppText>{texts.rules[code]}</AppText>
      </View>
      {lesson ? (
        <View style={styles.section}>
          <AppText variant="overline" tone="secondary">
            {texts.unlockedIn}
          </AppText>
          <AppText>
            {[
              formatCardDay(lesson.date),
              `${lesson.startTime}–${lesson.endTime}`,
              lesson.subjectName,
              lesson.className,
            ].join(' · ')}
          </AppText>
          <Pressable
            testID="achievement-open-substitution"
            accessibilityRole="link"
            onPress={() => onOpen(lesson.substitutionId)}
            hitSlop={12}
          >
            <AppText variant="labelMd" tone="link" style={styles.link}>
              {texts.seeSubstitution}
            </AppText>
          </Pressable>
        </View>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  content: { gap: theme.space[4] },
  top: { alignItems: 'center', gap: theme.space[3] },
  center: { textAlign: 'center' },
  flex: { flex: 1 },
  pill: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    paddingVertical: theme.space[1],
    paddingLeft: 10,
    paddingRight: theme.space[3],
    borderRadius: theme.radius.pill,
  },
  pillUnlocked: { backgroundColor: theme.color.feedback.success.bg },
  pillLocked: { backgroundColor: theme.color.bg.surfacePressed },
  unlockedText: { color: theme.color.feedback.success.fg },
  missingText: { color: theme.color.text.secondary },
  block: { gap: theme.space[2] },
  row: { flexDirection: 'row', alignItems: 'center', gap: theme.space[2] },
  shift: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: theme.space[3],
    paddingVertical: theme.space[1],
  },
  emptyCircle: {
    width: 20,
    height: 20,
    borderRadius: theme.radius.pill,
    borderWidth: 2,
    borderColor: theme.color.border.input,
  },
  section: { gap: theme.space[1] },
  link: { textDecorationLine: 'underline' },
});
