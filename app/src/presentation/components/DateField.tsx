import CalendarIcon from 'lucide-react-native/icons/calendar';
import CircleAlert from 'lucide-react-native/icons/circle-alert';
import { useState } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';

import type { YearMonth } from '@/domain/time/month-grid';
import { formatDateField, formatNumericDate } from '@/presentation/format/date-time';
import { theme } from '@/presentation/theme';

import { AppText } from './AppText';
import { CalendarSheet, type CalendarSheetProps } from './CalendarSheet';
import { fieldLineHitSlop, fieldMessageLine } from './TextField';

export interface DateFieldProps extends Pick<
  CalendarSheetProps,
  'today' | 'dayState' | 'legend' | 'texts'
> {
  label: string;
  value: string | null;
  placeholder: string;
  onChange: (date: string) => void;
  initialMonth: YearMonth;
  error?: string | null;
  helper?: string | null;
  disabled?: boolean;
  testID?: string;
  short?: boolean;
  clear?: { label: string; onClear: () => void } | null;
}

export function DateField({
  label,
  value,
  placeholder,
  onChange,
  initialMonth,
  error,
  helper,
  disabled = false,
  testID,
  clear,
  short = false,
  ...sheet
}: DateFieldProps) {
  const [open, setOpen] = useState(false);
  const shown = value ? (short ? formatNumericDate(value) : formatDateField(value)) : null;

  return (
    <View style={styles.field}>
      <AppText variant="labelMd">{label}</AppText>
      <Pressable
        testID={testID}
        accessibilityRole="button"
        accessibilityLabel={`${label}: ${shown ?? placeholder}`}
        accessibilityHint={error ?? helper ?? undefined}
        accessibilityState={{ disabled, expanded: open }}
        disabled={disabled}
        onPress={() => setOpen(true)}
        style={[styles.box, disabled && styles.boxDisabled, error ? styles.boxError : null]}
      >
        <AppText
          variant="bodyMd"
          tone={shown && !disabled ? 'primary' : 'tertiary'}
          style={styles.value}
          numberOfLines={1}
        >
          {shown ?? placeholder}
        </AppText>
        {error ? (
          <CircleAlert size={theme.size.icon.md} color={theme.color.text.error} />
        ) : (
          <CalendarIcon size={theme.size.icon.md} color={theme.color.text.secondary} />
        )}
      </Pressable>
      <View style={styles.message} testID={testID ? `${testID}-message` : undefined}>
        {error ? (
          <AppText variant="bodySm" tone="error" accessibilityLiveRegion="polite">
            {error}
          </AppText>
        ) : helper ? (
          <AppText variant="bodySm" tone="secondary">
            {helper}
          </AppText>
        ) : null}
        {clear && value && !disabled ? (
          <Pressable
            testID={testID ? `${testID}-clear` : undefined}
            accessibilityRole="button"
            accessibilityLabel={`${clear.label}: ${label}`}
            onPress={clear.onClear}
            hitSlop={fieldLineHitSlop}
            style={styles.clear}
          >
            <AppText variant="labelMd" tone="link">
              {clear.label}
            </AppText>
          </Pressable>
        ) : null}
      </View>
      {open ? (
        <CalendarSheet
          {...sheet}
          visible
          value={value}
          initialMonth={initialMonth}
          onConfirm={(date) => {
            setOpen(false);
            onChange(date);
          }}
          onClose={() => setOpen(false)}
        />
      ) : null}
    </View>
  );
}

const styles = StyleSheet.create({
  field: { gap: theme.space[2] },
  message: fieldMessageLine,
  box: {
    minHeight: theme.size.touch.comfortable,
    flexDirection: 'row',
    alignItems: 'center',
    gap: theme.space[2],
    paddingHorizontal: theme.space[4],
    borderRadius: theme.radius.md,
    borderWidth: 1,
    borderColor: theme.color.border.input,
    backgroundColor: theme.color.bg.surface,
  },
  boxDisabled: {
    backgroundColor: theme.color.bg.surfacePressed,
    borderColor: theme.color.border.subtle,
  },
  boxError: { borderColor: theme.color.text.error, borderWidth: 2 },
  value: { flex: 1 },
  clear: { alignSelf: 'flex-start' },
});
