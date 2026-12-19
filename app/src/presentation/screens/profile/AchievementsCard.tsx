import { useRouter } from 'expo-router';
import CircleAlert from 'lucide-react-native/icons/circle-alert';
import { StyleSheet, View } from 'react-native';

import { ACHIEVEMENT_LEVELS, MILESTONE, type Achievements } from '@/domain/models/achievement';
import { latestUnlocked, nextLevel, reachedLevel } from '@/domain/policies/achievements';
import { AchievementBadge } from '@/presentation/achievements/AchievementBadge';
import { achievementLabel, levelTitle } from '@/presentation/achievements/achievement-texts';
import { AppText, Button, ProgressBar } from '@/presentation/components';
import { formatInstantDay } from '@/presentation/format/date-time';
import { useAchievements } from '@/presentation/hooks/useAchievements';
import { t } from '@/presentation/i18n';
import { theme } from '@/presentation/theme';

const texts = t.achievements;

export function AchievementsCard() {
  const router = useRouter();
  const query = useAchievements();
  let body;
  if (query.data) {
    body = <CardContent view={query.data} />;
  } else if (query.isError) {
    body = (
      <>
        <View style={styles.errorRow} accessibilityRole="alert">
          <CircleAlert size={theme.size.icon.md} color={theme.color.feedback.error.fg} />
          <AppText variant="bodySm" style={styles.flex}>
            {texts.cardError}
          </AppText>
        </View>
        <Button variant="secondary" label={texts.retry} onPress={() => void query.refetch()} />
      </>
    );
  } else {
    body = <CardSkeleton />;
  }
  return (
    <View style={styles.card} testID="achievements-card">
      <AppText variant="overline" tone="secondary" accessibilityRole="header">
        {texts.title}
      </AppText>
      {body}
      {query.data ? (
        <Button
          testID="open-achievements"
          variant="tertiary"
          label={texts.seeAll}
          onPress={() => router.push('/achievements')}
        />
      ) : null}
    </View>
  );
}

function CardContent({ view }: { view: Achievements }) {
  const level = reachedLevel(view);
  const next = nextLevel(view);
  const reached = level ? ACHIEVEMENT_LEVELS.indexOf(level) : -1;
  const latest = latestUnlocked(view.achievements);
  const unlocked = view.achievements.filter((item) => item.unlockedAt).length;
  return (
    <>
      <View style={styles.levelRow}>
        <AchievementBadge code={MILESTONE[level ?? 'BRONZE']} unlocked={level !== null} size={64} />
        <View style={styles.flex}>
          <AppText variant="titleMd">{levelTitle(view)}</AppText>
          <AppText variant="bodySm" tone="secondary">
            {texts.periods(view.totalPeriods)}
          </AppText>
        </View>
      </View>
      <View style={styles.progress}>
        <ProgressBar
          value={next ? view.totalPeriods / next.minPeriods : 1}
          label={texts.levelProgress}
        />
        <View style={styles.progressRow}>
          <AppText style={styles.flex}>
            {next ? texts.missing(next.missing, texts.levels[next.level]) : texts.topLevel}
          </AppText>
          {next ? (
            <AppText variant="labelSm" tone="secondary">
              {texts.ofTarget(view.totalPeriods, next.minPeriods)}
            </AppText>
          ) : null}
        </View>
      </View>
      <View style={styles.columns}>
        {ACHIEVEMENT_LEVELS.map((entry, index) => (
          <View key={entry} style={styles.ladderStep}>
            <AchievementBadge code={MILESTONE[entry]} unlocked={index <= reached} size={32} />
            <AppText variant="labelSm" tone={index <= reached ? 'primary' : 'secondary'}>
              {texts.levels[entry]}
            </AppText>
            <AppText variant="caption" tone="tertiary">
              {texts.levelPeriods(
                view.levels.find((item) => item.level === entry)?.minPeriods ?? 0,
              )}
            </AppText>
          </View>
        ))}
      </View>
      <View style={styles.divider} />
      <View style={styles.progressRow}>
        <AppText variant="labelMd" style={styles.flex}>
          {texts.latest}
        </AppText>
        <AppText variant="labelSm" tone="secondary">
          {texts.ofTarget(unlocked, view.achievements.length)}
        </AppText>
      </View>
      {latest.length === 0 ? (
        <AppText variant="bodySm" tone="secondary">
          {texts.none}
        </AppText>
      ) : (
        <View style={styles.columns}>
          {[0, 1, 2].map((index) => {
            const item = latest[index];
            return item ? (
              <View
                key={item.code}
                style={styles.latest}
                accessible
                accessibilityLabel={achievementLabel(item)}
              >
                <AchievementBadge code={item.code} unlocked size={48} />
                <AppText variant="labelSm" style={styles.center}>
                  {texts.names[item.code]}
                </AppText>
                <AppText variant="caption" tone="tertiary">
                  {formatInstantDay(item.unlockedAt!)}
                </AppText>
              </View>
            ) : (
              <View key={index} style={styles.latest} />
            );
          })}
        </View>
      )}
    </>
  );
}

function CardSkeleton() {
  return (
    <View style={styles.skeleton} accessibilityLabel={texts.loading} accessible>
      <View style={styles.levelRow}>
        <View style={[styles.bone, styles.boneBadge]} />
        <View style={[styles.flex, styles.skeletonTexts]}>
          <View style={[styles.bone, styles.boneTitle]} />
          <View style={[styles.bone, styles.boneMeta]} />
        </View>
      </View>
      <View style={[styles.bone, styles.boneBar]} />
      <View style={styles.boneDots}>
        {[0, 1, 2, 3].map((index) => (
          <View key={index} style={[styles.bone, styles.boneDot]} />
        ))}
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  card: {
    gap: theme.space[4],
    padding: theme.space[4],
    borderRadius: theme.radius.lg,
    borderWidth: 1,
    borderColor: theme.color.border.subtle,
    backgroundColor: theme.color.bg.surface,
  },
  flex: { flex: 1 },
  center: { textAlign: 'center' },
  levelRow: { flexDirection: 'row', alignItems: 'center', gap: theme.space[4] },
  progress: { gap: theme.space[2] },
  progressRow: { flexDirection: 'row', alignItems: 'center', gap: theme.space[2] },
  columns: { flexDirection: 'row', gap: theme.space[2] },
  ladderStep: { flex: 1, alignItems: 'center', gap: theme.space[1] },
  latest: { flex: 1, alignItems: 'center', gap: 6 },
  divider: { height: 1, backgroundColor: theme.color.border.subtle },
  errorRow: { flexDirection: 'row', alignItems: 'flex-start', gap: theme.space[2] },
  skeleton: { gap: theme.space[4] },
  skeletonTexts: { gap: theme.space[2] },
  bone: { backgroundColor: theme.color.bg.surfacePressed, borderRadius: theme.radius.sm },
  boneBadge: { width: 64, height: 64, borderRadius: theme.radius.pill },
  boneTitle: { width: '60%', height: 16 },
  boneMeta: { width: '40%', height: 12 },
  boneBar: { height: 8, borderRadius: theme.radius.pill },
  boneDots: { flexDirection: 'row', justifyContent: 'space-between' },
  boneDot: { width: 32, height: 32, borderRadius: theme.radius.pill },
});
