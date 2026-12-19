import ArrowLeftRight from 'lucide-react-native/icons/arrow-left-right';
import CircleCheck from 'lucide-react-native/icons/circle-check';
import Hourglass from 'lucide-react-native/icons/hourglass';
import type { LucideIcon } from 'lucide-react-native';
import UserIcon from 'lucide-react-native/icons/user';
import { StyleSheet, View } from 'react-native';

import type { LeaveLesson } from '@/domain/models/leave';
import { lessonKey, type LeaveSummary, type LessonDecisions } from '@/domain/policies/leave';
import { AppText } from '@/presentation/components';
import { formatCardDay, formatDateField } from '@/presentation/format/date-time';
import { t } from '@/presentation/i18n';
import { ReviewCard } from '@/presentation/screens/substitution-form/parts';
import { timeRanges } from '@/presentation/screens/substitution-form/substitution-form';
import { theme } from '@/presentation/theme';

import { dayRange } from './leave-format';

const texts = t.leave;

export function joinAll(items: readonly string[]): string {
  if (items.length <= 1) return items[0] ?? '';
  return `${items.slice(0, -1).join(', ')} ${t.newSubstitution.and} ${items.at(-1)}`;
}

const daysOf = (lessons: readonly LeaveLesson[]) =>
  joinAll(
    [...new Set(lessons.map((lesson) => lesson.date))]
      .sort()
      .map((date) => formatCardDay(date).toLowerCase()),
  );

interface Group {
  key: string;
  icon: LucideIcon;
  text: string;
  first: string;
}

export function decisionGroups(lessons: readonly LeaveLesson[], decisions: LessonDecisions) {
  const byKey = new Map<
    string,
    { kind: 'substitute' | 'swap' | 'later'; name: string; lessons: LeaveLesson[] }
  >();
  for (const lesson of lessons) {
    const decision = decisions[lessonKey(lesson)];
    if (!decision) continue;
    const key =
      decision.kind === 'substitute'
        ? `substitute:${decision.id}`
        : decision.kind === 'swap'
          ? `swap:${decision.choice.teacherId}`
          : 'later';
    const name =
      decision.kind === 'substitute'
        ? decision.name
        : decision.kind === 'swap'
          ? decision.teacherName
          : '';
    const group = byKey.get(key) ?? { kind: decision.kind, name, lessons: [] };
    group.lessons.push(lesson);
    byKey.set(key, group);
  }
  return [...byKey.entries()]
    .map(([key, group]): Group & { kind: string; name: string; count: number } => ({
      key,
      kind: group.kind,
      name: group.name,
      count: group.lessons.length,
      first: group.lessons[0]!.date,
      icon: group.kind === 'swap' ? ArrowLeftRight : group.kind === 'later' ? Hourglass : UserIcon,
      text:
        group.kind === 'substitute'
          ? texts.personLine(group.name, group.lessons.length, daysOf(group.lessons))
          : group.kind === 'swap'
            ? texts.swapLine(group.name, group.lessons.length, daysOf(group.lessons))
            : texts.laterLine(group.lessons.length, daysOf(group.lessons)),
    }))
    .sort((a, b) => a.first.localeCompare(b.first));
}

export function SummaryStep({
  from,
  to,
  summary,
  justification,
  decisions,
  onChange,
}: {
  from: string;
  to: string;
  summary: LeaveSummary;
  justification: string;
  decisions: LessonDecisions;
  onChange: (step: 1 | 2 | 3) => void;
}) {
  const groups = decisionGroups(summary.lessons, decisions);
  const activity = summary.lessons.filter(
    (lesson) => decisions[lessonKey(lesson)]?.kind !== 'swap',
  ).length;
  const people = [
    ...new Map(
      groups
        .filter((group) => group.kind !== 'later')
        .map((group) => [group.key.slice(group.key.indexOf(':') + 1), group.name]),
    ).values(),
  ];
  const later = groups.find((group) => group.kind === 'later')?.count ?? 0;
  const outside = [
    ...summary.skipped.map(
      (event) =>
        `${dayRange(event.startDate, event.endDate)} (${texts.closedKind[event.type] ?? ''})`,
    ),
    ...summary.outside.map(
      (lesson) =>
        `${formatCardDay(lesson.date)}, ${timeRanges(lesson.timeSlots)} (${texts.openOutside})`,
    ),
  ];
  const dates =
    from === to
      ? formatDateField(from)
      : texts.dayRange(formatCardDay(from), formatDateField(to).toLowerCase());
  return (
    <>
      <AppText variant="titleMd" accessibilityRole="header">
        {texts.summaryTitle}
      </AppText>
      <ReviewCard
        testID="leave-review-period"
        title={texts.periodSection}
        onChange={() => onChange(1)}
        rows={[
          { label: texts.datesRow, value: dates },
          {
            label: texts.lessonsRow,
            value: texts.lessonsLine(summary.lessons.length, summary.days, summary.periods),
          },
          ...(outside.length > 0
            ? [
                {
                  label: texts.outsideRow,
                  value: joinAll(outside.map((item) => item.toLowerCase())).replace(/^./, (c) =>
                    c.toUpperCase(),
                  ),
                },
              ]
            : []),
        ]}
      />
      <ReviewCard
        testID="leave-review-justification"
        title={texts.justificationSection}
        onChange={() => onChange(2)}
        rows={[]}
      >
        <AppText>{justification.trim()}</AppText>
        <View style={styles.line}>
          <CircleCheck size={18} color={theme.color.feedback.success.fg} />
          <AppText variant="bodySm" style={[styles.flex, styles.success]}>
            {texts.declarationLine(activity)}
          </AppText>
        </View>
      </ReviewCard>
      <ReviewCard
        testID="leave-review-lessons"
        title={texts.lessonsSection}
        onChange={() => onChange(3)}
        rows={[]}
      >
        {groups.map((group) => (
          <View key={group.key} style={styles.line}>
            <group.icon size={18} color={theme.color.text.secondary} />
            <AppText style={styles.flex}>{group.text}</AppText>
          </View>
        ))}
      </ReviewCard>
      <ReviewCard title={texts.noticeSection} rows={[]}>
        <AppText variant="bodySm" tone="secondary">
          {[
            people.length > 0 ? texts.noticePeople(joinAll(people), people.length) : null,
            texts.noticeAdmin(later),
          ]
            .filter(Boolean)
            .join(' ')}
        </AppText>
      </ReviewCard>
    </>
  );
}

const styles = StyleSheet.create({
  flex: { flex: 1 },
  line: { flexDirection: 'row', alignItems: 'flex-start', gap: theme.space[2] },
  success: { color: theme.color.feedback.success.fg },
});
