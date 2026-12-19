import ChevronLeft from 'lucide-react-native/icons/chevron-left';
import ChevronRight from 'lucide-react-native/icons/chevron-right';
import { useState } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';

import { addMonths, monthGrid, monthOf, type YearMonth } from '@/domain/time/month-grid';
import { formatDaySpoken, formatMonthTitle } from '@/presentation/format/date-time';
import { theme } from '@/presentation/theme';

import { AppText } from './AppText';
import { BottomSheet } from './BottomSheet';
import { Button } from './Button';

export type DayAvailability =
  | { kind: 'available' }
  | { kind: 'unavailable'; reason: string }
  | { kind: 'holiday'; reason: string };

const AVAILABLE: DayAvailability = { kind: 'available' };

export interface CalendarSheetTexts {
  title: string;
  close: string;
  confirm: string;
  previousMonth: string;
  nextMonth: string;
  unavailable: string;
  weekdays: readonly string[];
}

export interface CalendarSheetProps {
  visible: boolean;
  value: string | null;
  initialMonth: YearMonth;
  today: string;
  dayState?: (date: string) => DayAvailability;
  legend?: (month: YearMonth) => readonly string[];
  texts: CalendarSheetTexts;
  onConfirm: (date: string) => void;
  onClose: () => void;
}

export function CalendarSheet({
  visible,
  value,
  initialMonth,
  today,
  dayState = () => AVAILABLE,
  legend,
  texts,
  onConfirm,
  onClose,
}: CalendarSheetProps) {
  const [month, setMonth] = useState<YearMonth>(value ? monthOf(value) : initialMonth);
  const [picked, setPicked] = useState<string | null>(value);
  const lines = legend?.(month) ?? [];

  return (
    <BottomSheet
      visible={visible}
      title={texts.title}
      onClose={onClose}
      closeLabel={texts.close}
      footer={
        <Button
          testID="calendar-confirm"
          label={texts.confirm}
          disabled={!picked}
          onPress={() => picked && onConfirm(picked)}
        />
      }
    >
      <View style={styles.monthBar}>
        <Pressable
          testID="calendar-previous"
          accessibilityRole="button"
          accessibilityLabel={texts.previousMonth}
          onPress={() => setMonth((current) => addMonths(current, -1))}
          hitSlop={8}
          style={styles.arrow}
        >
          <ChevronLeft size={theme.size.icon.lg} color={theme.color.text.primary} />
        </Pressable>
        <AppText variant="titleMd" accessibilityRole="header" accessibilityLiveRegion="polite">
          {formatMonthTitle(month.year, month.month)}
        </AppText>
        <Pressable
          testID="calendar-next"
          accessibilityRole="button"
          accessibilityLabel={texts.nextMonth}
          onPress={() => setMonth((current) => addMonths(current, 1))}
          hitSlop={8}
          style={styles.arrow}
        >
          <ChevronRight size={theme.size.icon.lg} color={theme.color.text.primary} />
        </Pressable>
      </View>

      <View style={styles.week} importantForAccessibility="no-hide-descendants">
        {texts.weekdays.map((letter, index) => (
          <AppText key={index} variant="labelSm" tone="secondary" style={styles.weekday}>
            {letter}
          </AppText>
        ))}
      </View>

      <View>
        {monthGrid(month).map((week) => (
          <View key={week[0]!.date} style={styles.week}>
            {week.map((day) => {
              const state = day.inMonth ? dayState(day.date) : AVAILABLE;
              const blocked = !day.inMonth || state.kind !== 'available';
              const selected = day.date === picked;
              const reason = state.kind === 'available' ? null : state.reason;
              return (
                <Pressable
                  key={day.date}
                  testID={`day-${day.date}`}
                  accessibilityRole="button"
                  accessibilityLabel={[
                    formatDaySpoken(day.date),
                    reason ? `${texts.unavailable}: ${reason}` : null,
                  ]
                    .filter(Boolean)
                    .join(', ')}
                  accessibilityState={{ disabled: blocked, selected }}
                  disabled={blocked}
                  onPress={() => setPicked(day.date)}
                  style={styles.cell}
                >
                  <View
                    style={[
                      styles.circle,
                      day.date === today && styles.today,
                      state.kind === 'holiday' && day.inMonth && styles.holiday,
                      selected && styles.selected,
                    ]}
                  >
                    <AppText
                      variant="bodyMd"
                      style={[
                        !day.inMonth && styles.outsideText,
                        state.kind === 'unavailable' && day.inMonth && styles.unavailableText,
                        selected && styles.selectedText,
                      ]}
                    >
                      {String(Number(day.date.slice(8)))}
                    </AppText>
                  </View>
                </Pressable>
              );
            })}
          </View>
        ))}
      </View>

      {lines.length > 0 ? (
        <View style={styles.legend}>
          {lines.map((line) => (
            <AppText key={line} variant="bodySm" tone="secondary">
              {`• ${line}`}
            </AppText>
          ))}
        </View>
      ) : null}
    </BottomSheet>
  );
}

const CELL = 44;

const styles = StyleSheet.create({
  monthBar: { flexDirection: 'row', alignItems: 'center', justifyContent: 'space-between' },
  arrow: {
    minWidth: theme.size.touch.min,
    minHeight: theme.size.touch.min,
    alignItems: 'center',
    justifyContent: 'center',
  },
  week: { flexDirection: 'row', justifyContent: 'space-between' },
  weekday: { width: CELL, textAlign: 'center' },
  cell: { width: CELL, height: CELL + 8, alignItems: 'center', justifyContent: 'center' },
  circle: {
    width: CELL,
    height: CELL,
    borderRadius: CELL / 2,
    alignItems: 'center',
    justifyContent: 'center',
  },
  today: { borderWidth: 2, borderColor: theme.color.action.primary },
  holiday: { backgroundColor: theme.color.feedback.warning.bg },
  selected: { backgroundColor: theme.color.action.primary, borderWidth: 0 },
  selectedText: {
    color: theme.color.text.onPrimary,
    fontFamily: theme.type.body.strong.fontFamily,
  },
  outsideText: { color: theme.color.text.disabled },
  unavailableText: { color: theme.color.text.disabled, textDecorationLine: 'line-through' },
  legend: { gap: theme.space[2] },
});
