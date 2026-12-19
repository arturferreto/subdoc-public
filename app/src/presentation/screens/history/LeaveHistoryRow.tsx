import CalendarRange from 'lucide-react-native/icons/calendar-range';
import ChevronDown from 'lucide-react-native/icons/chevron-down';
import type { ReactNode } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';

import type { SubstitutionStatus } from '@/domain/enums';
import type { HistoryLeave } from '@/domain/models/leave';
import type { SubstitutionSummary } from '@/domain/models/substitution';
import { AppText } from '@/presentation/components';
import { formatSpanSpoken } from '@/presentation/format/date-time';
import { t } from '@/presentation/i18n';
import { dayRange, leaveSpan } from '@/presentation/screens/leave/leave-format';
import { theme } from '@/presentation/theme';

const texts = t.leave;

const STATUSES: SubstitutionStatus[] = [
  'COMPLETED',
  'CONFIRMED',
  'WAITING_CONFIRMATION',
  'PENDING_SUBSTITUTE',
  'CANCELLED',
];

export function LeaveHistoryRow({
  leave,
  items,
  expanded,
  onToggle,
  renderCard,
}: {
  leave: HistoryLeave;
  items: readonly SubstitutionSummary[];
  expanded: boolean;
  onToggle: () => void;
  renderCard: (item: SubstitutionSummary) => ReactNode;
}) {
  const byDate = [...items].sort(
    (a, b) =>
      a.date.localeCompare(b.date) ||
      (a.timeSlots[0]?.startTime ?? '').localeCompare(b.timeSlots[0]?.startTime ?? ''),
  );
  const name = items[0]!.requesterName;
  const span = leaveSpan(leave.startDate, leave.endDate);
  const count =
    items.length < leave.lessonCount
      ? texts.historyFiltered(items.length, leave.lessonCount)
      : texts.lessons(leave.lessonCount);
  const statuses = STATUSES.filter((status) => leave.statusCounts[status] > 0).map((status) =>
    texts.statusCount[status](leave.statusCounts[status]),
  );
  const counts = statuses.join(' · ');
  const label = [
    texts.historyA11y(name, formatSpanSpoken(leave.startDate, leave.endDate)),
    count,
    ...statuses,
  ].join(', ');

  return (
    <View style={styles.container}>
      <Pressable
        testID={`history-leave-${leave.id}`}
        accessibilityRole="button"
        accessibilityState={{ expanded }}
        accessibilityLabel={label}
        onPress={onToggle}
        style={({ pressed }) => [styles.header, pressed && styles.pressed]}
      >
        <View style={styles.texts}>
          <View style={styles.overline}>
            <CalendarRange size={16} color={theme.color.action.primary} />
            <AppText variant="overline" style={styles.primary}>
              {texts.historyOverline}
            </AppText>
          </View>
          <AppText variant="bodyStrong">{texts.historyTitle(name, span)}</AppText>
          <AppText variant="bodySm" tone="secondary">
            {`${dayRange(byDate[0]!.date, byDate.at(-1)!.date)} · ${count}`}
          </AppText>
          {counts ? (
            <AppText variant="bodySm" tone="secondary">
              {counts}
            </AppText>
          ) : null}
        </View>
        <View style={[styles.chevron, expanded && styles.turned]}>
          <ChevronDown size={24} color={theme.color.text.secondary} />
        </View>
      </Pressable>
      {expanded ? (
        <>
          <View style={styles.divider} />
          <View style={styles.list}>
            {byDate.map((item) => (
              <View key={item.id}>{renderCard(item)}</View>
            ))}
          </View>
        </>
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  container: {
    borderRadius: theme.radius.lg,
    borderWidth: 1,
    borderColor: theme.color.border.subtle,
    backgroundColor: theme.color.bg.surface,
    overflow: 'hidden',
  },
  header: {
    flexDirection: 'row',
    gap: theme.space[2],
    paddingTop: theme.space[4],
    paddingRight: theme.space[2],
    paddingBottom: theme.space[4],
    paddingLeft: theme.space[4],
  },
  pressed: { backgroundColor: theme.color.bg.surfacePressed },
  texts: { flex: 1, gap: theme.space[1] },
  overline: { flexDirection: 'row', alignItems: 'center', gap: theme.space[1] },
  primary: { color: theme.color.action.primary },
  chevron: {
    minWidth: theme.size.touch.min,
    minHeight: theme.size.touch.min,
    alignItems: 'center',
    justifyContent: 'center',
  },
  turned: { transform: [{ rotate: '180deg' }] },
  divider: { height: 1, backgroundColor: theme.color.border.subtle },
  list: { padding: theme.space[3], gap: theme.space[2] },
});
