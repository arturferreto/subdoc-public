import { Pressable, StyleSheet, View } from 'react-native';

import { mergeSlotRanges, type TimeRange } from '@/domain/policies/week-agenda';
import type { Substitution } from '@/domain/models/substitution';
import { formatCardDay } from '@/presentation/format/date-time';
import { statusLabel, t } from '@/presentation/i18n';
import { theme } from '@/presentation/theme';

import { AppText } from './AppText';
import { OverdueBadge, ReviewBadge, StatusBadge } from './StatusBadge';

const range = ({ start, end }: TimeRange) => `${start}–${end}`;

export function timeText(substitution: Pick<Substitution, 'timeSlots'>): string {
  const ranges = mergeSlotRanges(substitution.timeSlots);
  if (ranges.length <= 2) return ranges.map(range).join(' · ');
  return `${range(ranges[0]!)} ${t.week.extraPeriods(ranges.length - 1)}`;
}

export type CardSubstitution = Pick<
  Substitution,
  | 'id'
  | 'requesterId'
  | 'requesterName'
  | 'substituteId'
  | 'substituteName'
  | 'status'
  | 'reviewRequired'
  | 'date'
  | 'timeSlots'
> & { classSwap?: Substitution['classSwap'] };

export interface SubstitutionCardProps {
  substitution: CardSubstitution;
  awaitingYou: boolean;
  swapDay?: boolean;
  overdue?: boolean;
  inactiveIds?: ReadonlySet<string>;
  onPress: () => void;
}

export function SubstitutionCard({
  substitution,
  awaitingYou,
  swapDay = false,
  overdue = false,
  inactiveIds,
  onPress,
}: SubstitutionCardProps) {
  const inactive = (id: string | null) => id !== null && inactiveIds?.has(id) === true;
  const spoken = (id: string | null, name: string) =>
    inactive(id) ? t.filters.inactive(name) : name;
  const suffix = (id: string | null) =>
    inactive(id) ? (
      <AppText variant="bodyStrong" tone="secondary">
        {t.filters.inactiveSuffix}
      </AppText>
    ) : null;
  const lesson = swapDay && substitution.classSwap ? substitution.classSwap : substitution;
  const nameTone = substitution.status === 'CANCELLED' ? 'secondary' : 'primary';
  const day = formatCardDay(lesson.date);
  const time = timeText(lesson);
  const status = [
    statusLabel[substitution.status],
    overdue ? t.week.overdue : null,
    substitution.reviewRequired ? t.review.badge : null,
  ]
    .filter(Boolean)
    .join(', ');
  return (
    <Pressable
      testID={`substitution-${substitution.id}${swapDay ? '-swap' : ''}`}
      accessibilityRole="button"
      accessibilityLabel={
        swapDay
          ? t.week.swapCardLabel(
              spoken(substitution.requesterId, substitution.requesterName),
              spoken(substitution.substituteId, substitution.substituteName ?? ''),
              day,
              time,
              status,
              awaitingYou,
            )
          : t.week.cardLabel(
              spoken(substitution.requesterId, substitution.requesterName),
              substitution.substituteName &&
                spoken(substitution.substituteId, substitution.substituteName),
              day,
              time,
              status,
              awaitingYou,
            )
      }
      onPress={onPress}
      style={({ pressed }) => [styles.card, pressed && styles.pressed]}
    >
      {awaitingYou ? <View style={styles.accent} /> : null}
      <AppText variant="bodyStrong" tone={nameTone} numberOfLines={2}>
        {substitution.requesterName}
        {suffix(substitution.requesterId)}
        <AppText variant="bodyStrong" tone={nameTone} accessibilityLabel={t.week.to}>
          {' → '}
        </AppText>
        {substitution.substituteName ? (
          <>
            {substitution.substituteName}
            {suffix(substitution.substituteId)}
          </>
        ) : (
          <AppText variant="bodyStrong" tone="secondary" style={styles.italic}>
            {t.week.noSubstitute}
          </AppText>
        )}
      </AppText>
      <AppText variant="bodySm" tone="secondary">
        {swapDay ? `${t.week.swapLesson} · ${day} · ${time}` : `${day} · ${time}`}
      </AppText>
      <View style={styles.badges}>
        <StatusBadge status={substitution.status} size="md" />
        {overdue ? <OverdueBadge /> : null}
        {substitution.reviewRequired ? <ReviewBadge /> : null}
      </View>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  card: {
    minHeight: 72,
    gap: 6,
    padding: theme.space[4],
    overflow: 'hidden',
    backgroundColor: theme.color.bg.surface,
    borderRadius: theme.radius.lg,
    borderWidth: 1,
    borderColor: theme.color.border.subtle,
    ...theme.elevation[1],
  },
  accent: {
    position: 'absolute',
    left: 0,
    top: 0,
    bottom: 0,
    width: 4,
    backgroundColor: theme.color.status.waiting.border,
  },
  pressed: { backgroundColor: theme.color.bg.surfacePressed },
  italic: { fontStyle: 'italic' },
  badges: { flexDirection: 'row', flexWrap: 'wrap', gap: theme.space[2] },
});
