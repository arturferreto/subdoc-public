import Check from 'lucide-react-native/icons/check';
import X from 'lucide-react-native/icons/x';
import { Pressable, StyleSheet, View } from 'react-native';

import { theme } from '@/presentation/theme';

import { AppText } from './AppText';

export interface FilterChipOption<T extends string> {
  value: T;
  label: string;
}

export interface FilterChipsProps<T extends string> {
  label: string;
  options: readonly FilterChipOption<T>[];
  value: T;
  onChange: (value: T) => void;
}

function Chip({
  label,
  checked,
  role,
  testID,
  onPress,
}: {
  label: string;
  checked: boolean;
  role: 'radio' | 'checkbox';
  testID: string;
  onPress: () => void;
}) {
  return (
    <Pressable
      testID={testID}
      accessibilityRole={role}
      accessibilityLabel={label}
      accessibilityState={{ checked }}
      onPress={onPress}
      style={[styles.chip, checked && styles.selected]}
    >
      {checked ? <Check size={theme.size.icon.sm} color={theme.color.action.primary} /> : null}
      <AppText variant="labelMd" tone={checked ? 'link' : 'primary'}>
        {label}
      </AppText>
    </Pressable>
  );
}

export function FilterChips<T extends string>({
  label,
  options,
  value,
  onChange,
}: FilterChipsProps<T>) {
  return (
    <View style={styles.row} accessibilityRole="radiogroup" accessibilityLabel={label}>
      {options.map((option) => (
        <Chip
          key={option.value}
          testID={`chip-${option.value}`}
          role="radio"
          label={option.label}
          checked={option.value === value}
          onPress={() => onChange(option.value)}
        />
      ))}
    </View>
  );
}

export function ToggleChips<T extends string>({
  label,
  options,
  values,
  onToggle,
}: {
  label: string;
  options: readonly FilterChipOption<T>[];
  values: readonly T[];
  onToggle: (value: T) => void;
}) {
  return (
    <View style={styles.row} accessibilityLabel={label}>
      {options.map((option) => (
        <Chip
          key={option.value}
          testID={`chip-${option.value}`}
          role="checkbox"
          label={option.label}
          checked={values.includes(option.value)}
          onPress={() => onToggle(option.value)}
        />
      ))}
    </View>
  );
}

export function ChipButton({
  label,
  onPress,
  testID,
}: {
  label: string;
  onPress: () => void;
  testID?: string;
}) {
  return (
    <Pressable testID={testID} accessibilityRole="button" onPress={onPress} style={styles.chip}>
      <AppText variant="labelMd">{label}</AppText>
    </Pressable>
  );
}

export function RemovableChip({
  label,
  removeLabel,
  onRemove,
}: {
  label: string;
  removeLabel: string;
  onRemove: () => void;
}) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={removeLabel}
      onPress={onRemove}
      style={[styles.chip, styles.selected]}
    >
      <AppText variant="labelMd" tone="link" numberOfLines={1} style={styles.shrink}>
        {label}
      </AppText>
      <X size={theme.size.icon.sm} color={theme.color.action.primary} />
    </Pressable>
  );
}

const styles = StyleSheet.create({
  row: { flexDirection: 'row', flexWrap: 'wrap', gap: theme.space[2] },
  chip: {
    minHeight: theme.size.touch.min,
    maxWidth: '100%',
    flexDirection: 'row',
    alignItems: 'center',
    gap: theme.space[1],
    paddingHorizontal: theme.space[4],
    borderRadius: theme.radius.pill,
    borderWidth: 1,
    borderColor: theme.color.border.input,
    backgroundColor: theme.color.bg.surface,
  },
  selected: {
    backgroundColor: theme.color.action.primarySubtle,
    borderColor: theme.color.action.primary,
  },
  shrink: { flexShrink: 1 },
});
