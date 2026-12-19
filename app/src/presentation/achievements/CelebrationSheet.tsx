import Sparkles from 'lucide-react-native/icons/sparkles';
import { useEffect, useState, type ReactNode } from 'react';
import { AccessibilityInfo, Animated, ScrollView, StyleSheet, View } from 'react-native';

import {
  MILESTONE,
  milestoneLevel,
  type Achievement,
  type Achievements,
} from '@/domain/models/achievement';
import { nextLevel, reachedLevel, type Celebration } from '@/domain/policies/achievements';
import { AppText, BottomSheet, Button } from '@/presentation/components';
import { t } from '@/presentation/i18n';
import { theme } from '@/presentation/theme';

import { AchievementBadge } from './AchievementBadge';
import { levelTitle } from './achievement-texts';

const texts = t.achievements;
const copy = texts.celebration;

export function CelebrationSheet({
  celebration,
  view,
  onSeeAll,
  onClose,
}: {
  celebration: Celebration | null;
  view: Achievements | undefined;
  onSeeAll: () => void;
  onClose: () => void;
}) {
  const [last, setLast] = useState(celebration);
  if (celebration && celebration !== last) setLast(celebration);
  const shown = celebration ?? last;
  return (
    <BottomSheet
      visible={celebration !== null}
      onClose={onClose}
      closeLabel={copy.close}
      showClose={false}
    >
      {shown && view ? (
        <ScrollView>
          <Body celebration={shown} view={view} onSeeAll={onSeeAll} onClose={onClose} />
        </ScrollView>
      ) : null}
    </BottomSheet>
  );
}

function pastText(achievement: Achievement, view: Achievements): string {
  const level = milestoneLevel(achievement.code);
  const threshold = view.levels.find((entry) => entry.level === level)?.minPeriods;
  return level && threshold ? texts.pastMilestone(threshold) : (texts.past[achievement.code] ?? '');
}

function Body({
  celebration,
  view,
  onSeeAll,
  onClose,
}: {
  celebration: Celebration;
  view: Achievements;
  onSeeAll: () => void;
  onClose: () => void;
}) {
  const { kind, items } = celebration;
  const first = items[0]!;
  let badge: ReactNode = null;
  let title: string;
  let text: string | null = null;
  let extra: ReactNode = null;
  if (kind === 'single') {
    badge = <AchievementBadge code={first.code} unlocked size={96} />;
    title = texts.names[first.code];
    text = pastText(first, view);
  } else if (kind === 'level') {
    const level = milestoneLevel(first.code)!;
    const next = nextLevel(view);
    badge = <AchievementBadge code={MILESTONE[level]} unlocked size={96} />;
    title = copy.levelTitle(texts.levels[level]);
    text = `${texts.periods(view.totalPeriods)}. ${
      next ? copy.levelNext(next.missing, texts.levels[next.level]) : texts.topLevel
    }`;
  } else if (kind === 'several') {
    title = copy.several(items.length);
    extra = (
      <View style={styles.list}>
        {items.map((item) => (
          <View key={item.code} style={styles.row}>
            <AchievementBadge code={item.code} unlocked size={48} />
            <View style={styles.flex}>
              <AppText variant="bodyStrong">{texts.names[item.code]}</AppText>
              <AppText variant="bodySm" tone="secondary">
                {pastText(item, view)}
              </AppText>
            </View>
          </View>
        ))}
      </View>
    );
  } else {
    const level = reachedLevel(view);
    title = copy.historyTitle;
    text = copy.historyText;
    extra = (
      <View style={styles.box}>
        <View style={styles.levelRow}>
          <PopIn>
            <AchievementBadge
              code={MILESTONE[level ?? 'BRONZE']}
              unlocked={level !== null}
              size={64}
            />
          </PopIn>
          <View style={styles.flex}>
            <AppText variant="titleMd">{levelTitle(view)}</AppText>
            <AppText variant="bodySm" tone="secondary">
              {texts.periods(view.totalPeriods)}
            </AppText>
          </View>
        </View>
        <View style={styles.badges}>
          {items.map((item) => (
            <AchievementBadge key={item.code} code={item.code} unlocked size={40} />
          ))}
        </View>
        <AppText variant="bodySm" tone="secondary">
          {copy.historyCount(items.length)}
        </AppText>
      </View>
    );
  }
  return (
    <View style={styles.content} testID={`celebration-${kind}`}>
      <View style={styles.top}>
        <View style={styles.overline}>
          <Sparkles size={theme.size.icon.sm} color={theme.color.action.primary} />
          <AppText variant="overline" style={styles.overlineText}>
            {copy.overline[kind]}
          </AppText>
        </View>
        {badge ? <PopIn>{badge}</PopIn> : null}
        <AppText variant="titleLg" accessibilityRole="header" style={styles.center}>
          {title}
        </AppText>
        {text ? (
          <AppText tone="secondary" style={styles.center}>
            {text}
          </AppText>
        ) : null}
      </View>
      {extra}
      <View style={styles.actions}>
        <Button testID="celebration-see-all" label={copy.seeAll} onPress={onSeeAll} />
        <Button
          variant="tertiary"
          label={kind === 'history' ? copy.notNow : copy.close}
          onPress={onClose}
        />
      </View>
    </View>
  );
}

function PopIn({ children }: { children: ReactNode }) {
  const [scale] = useState(() => new Animated.Value(0.8));
  const [opacity] = useState(() => new Animated.Value(0));
  useEffect(() => {
    let active = true;
    void AccessibilityInfo.isReduceMotionEnabled().then((reduce) => {
      if (!active) return;
      if (reduce) {
        scale.setValue(1);
        Animated.timing(opacity, {
          toValue: 1,
          duration: theme.motion.fast,
          useNativeDriver: true,
        }).start();
      } else {
        opacity.setValue(1);
        Animated.spring(scale, {
          toValue: 1,
          ...theme.motion.spring.sheet,
          useNativeDriver: true,
        }).start();
      }
    });
    return () => {
      active = false;
    };
  }, [opacity, scale]);
  return <Animated.View style={{ opacity, transform: [{ scale }] }}>{children}</Animated.View>;
}

const styles = StyleSheet.create({
  content: { gap: theme.space[4] },
  top: { alignItems: 'center', gap: theme.space[3] },
  overline: { flexDirection: 'row', alignItems: 'center', gap: 6 },
  overlineText: { color: theme.color.action.primary },
  center: { textAlign: 'center' },
  flex: { flex: 1, gap: 2 },
  list: { gap: theme.space[3] },
  row: { flexDirection: 'row', alignItems: 'center', gap: theme.space[3] },
  levelRow: { flexDirection: 'row', alignItems: 'center', gap: theme.space[4] },
  box: {
    gap: theme.space[4],
    padding: theme.space[4],
    borderRadius: theme.radius.lg,
    backgroundColor: theme.color.bg.canvas,
  },
  badges: { flexDirection: 'row', flexWrap: 'wrap', gap: theme.space[2] },
  actions: { gap: theme.space[2] },
});
