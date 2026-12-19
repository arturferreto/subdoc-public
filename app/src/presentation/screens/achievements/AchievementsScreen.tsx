import { useLocalSearchParams, useRouter } from 'expo-router';
import CircleCheck from 'lucide-react-native/icons/circle-check';
import Lock from 'lucide-react-native/icons/lock';
import { useEffect, useState } from 'react';
import { Pressable, ScrollView, StyleSheet, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import {
  isAchievementCode,
  MILESTONE,
  type Achievement,
  type AchievementCode,
  type Achievements,
} from '@/domain/models/achievement';
import { groupAchievements, reachedLevel } from '@/domain/policies/achievements';
import { AchievementBadge } from '@/presentation/achievements/AchievementBadge';
import {
  achievementLabel,
  levelTitle,
  progressText,
} from '@/presentation/achievements/achievement-texts';
import { useCelebrate } from '@/presentation/achievements/useCelebrate';
import { AppText, OfflineBanner, ProgressBar, StateBlock } from '@/presentation/components';
import { formatInstantDate } from '@/presentation/format/date-time';
import { useAchievements } from '@/presentation/hooks/useAchievements';
import { t } from '@/presentation/i18n';
import { useMe } from '@/presentation/session/SessionContext';
import { theme } from '@/presentation/theme';
import { useIsOnline } from '@/services/connectivity';

import { AchievementSheet } from './AchievementSheet';

const texts = t.achievements;

export function AchievementsScreen() {
  const router = useRouter();
  const online = useIsOnline();
  const query = useAchievements();
  const { code } = useLocalSearchParams<{ code?: string }>();
  const [open, setOpen] = useState<AchievementCode | null>(() =>
    isAchievementCode(code) ? code : null,
  );
  const view = query.data;
  const celebrate = useCelebrate(useMe()?.id ?? '');

  useEffect(() => {
    celebrate(
      view?.achievements
        .filter((item) => item.unlockedAt !== null && !item.celebrated)
        .map((item) => item.code) ?? [],
    );
  }, [view, celebrate]);

  let body;
  if (view) {
    body = <Content view={view} onOpen={setOpen} />;
  } else if (query.isError) {
    body = (
      <StateBlock
        kind={online ? 'error' : 'offline'}
        title={online ? texts.errorTitle : t.offline.title}
        description={online ? texts.errorText : texts.offlineText}
        actionLabel={texts.retry}
        onAction={() => void query.refetch()}
      />
    );
  } else {
    body = (
      <View style={styles.content} accessible accessibilityLabel={texts.loading}>
        {[0, 1, 2].map((index) => (
          <View key={index} style={styles.skeletonCard} />
        ))}
      </View>
    );
  }

  return (
    <SafeAreaView style={styles.safeArea} edges={['bottom']}>
      {!online && view ? <OfflineBanner /> : null}
      <ScrollView>{body}</ScrollView>
      <AchievementSheet
        achievement={view?.achievements.find((item) => item.code === open) ?? null}
        onClose={() => setOpen(null)}
        onOpenSubstitution={(id) => {
          setOpen(null);
          router.push({ pathname: '/substitutions/[id]', params: { id } });
        }}
      />
    </SafeAreaView>
  );
}

function Content({
  view,
  onOpen,
}: {
  view: Achievements;
  onOpen: (code: AchievementCode) => void;
}) {
  const level = reachedLevel(view);
  const unlocked = view.achievements.filter((item) => item.unlockedAt).length;
  const total = view.achievements.length;
  return (
    <View style={styles.content}>
      <View style={styles.summary}>
        <View style={styles.summaryRow}>
          <AchievementBadge
            code={MILESTONE[level ?? 'BRONZE']}
            unlocked={level !== null}
            size={48}
          />
          <View style={styles.flex}>
            <AppText variant="titleMd">{texts.summary(unlocked, total)}</AppText>
            <AppText variant="bodySm" tone="secondary">
              {texts.summaryLevel(levelTitle(view), texts.periods(view.totalPeriods))}
            </AppText>
          </View>
        </View>
        <ProgressBar value={total ? unlocked / total : 0} label={texts.summary(unlocked, total)} />
      </View>
      {groupAchievements(view.achievements).map((entry) => (
        <View key={entry.group} style={styles.group}>
          <View style={styles.groupTitle}>
            <AppText
              variant="overline"
              tone="secondary"
              accessibilityRole="header"
              style={styles.flex}
            >
              {texts.groups[entry.group]}
            </AppText>
            <AppText variant="labelSm" tone="secondary">
              {texts.ofTarget(entry.unlocked, entry.items.length)}
            </AppText>
          </View>
          {pairs(entry.items).map((row) => (
            <View key={row[0].code} style={styles.gridRow}>
              {row.map((item) => (
                <AchievementCard
                  key={item.code}
                  achievement={item}
                  onPress={() => onOpen(item.code)}
                />
              ))}
              {row.length === 1 ? <View style={styles.flex} /> : null}
            </View>
          ))}
        </View>
      ))}
      <AppText variant="bodySm" tone="tertiary">
        {texts.footnote}
      </AppText>
    </View>
  );
}

const pairs = (items: Achievement[]) =>
  items.flatMap((item, index) => (index % 2 === 0 ? [items.slice(index, index + 2)] : [])) as [
    Achievement,
    ...Achievement[],
  ][];

function AchievementCard({
  achievement,
  onPress,
}: {
  achievement: Achievement;
  onPress: () => void;
}) {
  const { code, unlockedAt, progress } = achievement;
  const progressLine = progressText(achievement);
  return (
    <Pressable
      testID={`achievement-${code}`}
      accessibilityRole="button"
      accessibilityLabel={achievementLabel(achievement)}
      onPress={onPress}
      style={({ pressed }) => [styles.card, pressed && styles.pressed]}
    >
      <AchievementBadge code={code} unlocked={unlockedAt !== null} size={48} lockMark />
      <AppText variant="labelMd">{texts.names[code]}</AppText>
      {unlockedAt ? (
        <View style={styles.situation}>
          <CircleCheck size={theme.size.icon.sm} color={theme.color.feedback.success.fg} />
          <AppText variant="bodySm" tone="secondary">
            {formatInstantDate(unlockedAt)}
          </AppText>
        </View>
      ) : progress && progressLine ? (
        <View style={styles.progress}>
          <ProgressBar value={progress.current / progress.target} label={progressLine} height={6} />
          <AppText variant="bodySm" tone="secondary">
            {progressLine}
          </AppText>
        </View>
      ) : (
        <View style={styles.situation}>
          <Lock size={theme.size.icon.sm} color={theme.color.text.tertiary} />
          <AppText variant="bodySm" tone="tertiary">
            {texts.locked}
          </AppText>
        </View>
      )}
    </Pressable>
  );
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: theme.color.bg.canvas },
  content: {
    gap: theme.space[6],
    paddingHorizontal: theme.space[4],
    paddingTop: theme.space[4],
    paddingBottom: theme.space[6],
  },
  flex: { flex: 1 },
  summary: {
    gap: theme.space[3],
    padding: theme.space[4],
    borderRadius: theme.radius.lg,
    borderWidth: 1,
    borderColor: theme.color.border.subtle,
    backgroundColor: theme.color.bg.surface,
  },
  summaryRow: { flexDirection: 'row', alignItems: 'center', gap: theme.space[3] },
  group: { gap: theme.space[3] },
  groupTitle: { flexDirection: 'row', alignItems: 'center', gap: theme.space[2] },
  gridRow: { flexDirection: 'row', gap: theme.space[3] },
  card: {
    flex: 1,
    gap: theme.space[2],
    padding: theme.space[3],
    borderRadius: theme.radius.lg,
    borderWidth: 1,
    borderColor: theme.color.border.subtle,
    backgroundColor: theme.color.bg.surface,
  },
  pressed: { backgroundColor: theme.color.bg.surfacePressed },
  situation: { flexDirection: 'row', alignItems: 'center', gap: 6 },
  progress: { gap: 6 },
  skeletonCard: {
    height: 120,
    borderRadius: theme.radius.lg,
    backgroundColor: theme.color.bg.surfacePressed,
  },
});
