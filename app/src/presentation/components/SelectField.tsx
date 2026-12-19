import ChevronDown from 'lucide-react-native/icons/chevron-down';
import CircleAlert from 'lucide-react-native/icons/circle-alert';
import { useState } from 'react';
import { Pressable, StyleSheet, View } from 'react-native';

import { theme } from '@/presentation/theme';

import { AppText } from './AppText';
import { OptionSheet, type OptionSheetProps } from './OptionSheet';
import { fieldMessageLine } from './TextField';

export interface SelectFieldProps<T extends string> extends Pick<
  OptionSheetProps<T>,
  'options' | 'closeLabel' | 'emptyText' | 'search'
> {
  label: string;
  value: T | null;
  valueLabel: string | null;
  placeholder: string;
  onChange: (value: T) => void;
  sheetTitle?: string;
  error?: string | null;
  helper?: string | null;
  disabled?: boolean;
  testID?: string;
}

export function SelectField<T extends string>({
  label,
  value,
  valueLabel,
  placeholder,
  onChange,
  sheetTitle,
  error,
  helper,
  disabled = false,
  testID,
  ...sheet
}: SelectFieldProps<T>) {
  const [open, setOpen] = useState(false);

  return (
    <View style={styles.field}>
      <AppText variant="labelMd">{label}</AppText>
      <Pressable
        testID={testID}
        accessibilityRole="button"
        accessibilityLabel={`${label}: ${valueLabel ?? placeholder}`}
        accessibilityHint={error ?? helper ?? undefined}
        accessibilityState={{ disabled, expanded: open }}
        disabled={disabled}
        onPress={() => setOpen(true)}
        style={[styles.box, disabled && styles.boxDisabled, error ? styles.boxError : null]}
      >
        <AppText
          variant="bodyMd"
          tone={valueLabel && !disabled ? 'primary' : 'tertiary'}
          style={styles.value}
          numberOfLines={1}
        >
          {valueLabel ?? placeholder}
        </AppText>
        {error ? (
          <CircleAlert size={theme.size.icon.md} color={theme.color.text.error} />
        ) : (
          <ChevronDown size={theme.size.icon.md} color={theme.color.text.secondary} />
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
      </View>
      <OptionSheet
        {...sheet}
        visible={open}
        title={sheetTitle ?? label}
        selected={value}
        onSelect={(next) => {
          setOpen(false);
          onChange(next);
        }}
        onClose={() => setOpen(false)}
      />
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
});
