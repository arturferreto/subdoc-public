import { StyleSheet, View } from 'react-native';

import type { ClassSwap, Substitution } from '@/domain/models/substitution';
import { AppText } from '@/presentation/components';
import { formatWeekdayDay } from '@/presentation/format/date-time';
import { t } from '@/presentation/i18n';
import { timeRanges } from '@/presentation/screens/substitution-form/substitution-form';
import { theme } from '@/presentation/theme';

const texts = t.detail;
const firstName = (name: string) => name.split(' ')[0] ?? name;

export type SwapSummarySource = Pick<
  Substitution,
  | 'requesterId'
  | 'requesterName'
  | 'substituteId'
  | 'substituteName'
  | 'date'
  | 'timeSlots'
  | 'subjectName'
  | 'className'
> & {
  classSwap: Pick<ClassSwap, 'offeringId' | 'subjectName' | 'date' | 'timeSlots'> | null;
};

export function SwapSummary({
  substitution: s,
  meId,
  compact = false,
}: {
  substitution: SwapSummarySource;
  meId: string;
  compact?: boolean;
}) {
  const swap = s.classSwap;
  if (!swap) return null;
  const swapTeacher = s.substituteName ?? '';
  const total = s.timeSlots.length;
  const count = swap.timeSlots.length;
  const fewer = count < total;
  const forClass = compact ? '' : texts.swapForClass(s.className);
  const blocks = [
    {
      whose:
        s.requesterId === meId
          ? texts.swapYourLesson
          : texts.swapLessonOf(firstName(s.requesterName)),
      day: formatWeekdayDay(s.date),
      times: timeRanges(s.timeSlots),
      count: texts.swapPeriods(total),
      spoken: undefined,
      body:
        (s.substituteId === meId
          ? texts.swapYouGive(swap.subjectName)
          : texts.swapGives(swapTeacher, swap.subjectName)) + forClass,
    },
    {
      whose:
        s.substituteId === meId ? texts.swapYourLesson : texts.swapLessonOf(firstName(swapTeacher)),
      day: formatWeekdayDay(swap.date),
      times: timeRanges(swap.timeSlots),
      count: fewer ? texts.swapPeriodsOf(count, total) : texts.swapPeriods(count),
      spoken: fewer ? texts.swapCovers(count, total) : undefined,
      body:
        (s.requesterId === meId
          ? texts.swapYouGive(s.subjectName)
          : texts.swapGives(s.requesterName, s.subjectName)) + forClass,
    },
  ];
  return (
    <View style={styles.summary}>
      <AppText variant="labelMd">{texts.swapSummary}</AppText>
      {blocks.map((block) => (
        <View key={block.day + block.whose} style={styles.block}>
          <AppText
            variant="labelSm"
            style={styles.blockTitle}
            accessibilityLabel={
              block.spoken
                ? `${block.whose}, ${block.day}, ${block.times}, ${block.spoken}`
                : undefined
            }
          >
            {texts.swapBlockTitle(
              block.whose,
              block.day,
              compact ? null : block.times,
              block.count,
            )}
          </AppText>
          <AppText variant="bodyMd">{block.body}</AppText>
        </View>
      ))}
    </View>
  );
}

const styles = StyleSheet.create({
  summary: { gap: theme.space[3] },
  block: {
    gap: theme.space[1],
    padding: theme.space[3],
    borderRadius: theme.radius.md,
    backgroundColor: theme.color.action.primarySubtle,
  },
  blockTitle: { color: theme.color.action.primary },
});
