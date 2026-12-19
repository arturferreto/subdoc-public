import { StyleSheet, Switch, View } from 'react-native';

import { theme } from '@/presentation/theme';

import { AppText } from './AppText';

export interface SwitchRowProps {
  label: string;
  description?: string;
  value: boolean;
  onValueChange: (value: boolean) => void;
  disabled?: boolean;
  testID?: string;
}

export function SwitchRow({
  label,
  description,
  value,
  onValueChange,
  disabled = false,
  testID,
}: SwitchRowProps) {
  return (
    <View style={styles.row}>
      <View style={styles.label}>
        <AppText variant="bodyMd">{label}</AppText>
        {description ? (
          <AppText variant="bodySm" tone="secondary">
            {description}
          </AppText>
        ) : null}
      </View>
      <Switch
        testID={testID}
        accessibilityLabel={description ? `${label}, ${description}` : label}
        accessibilityState={{ disabled, checked: value }}
        value={value}
        onValueChange={onValueChange}
        disabled={disabled}
        trackColor={{ true: theme.color.action.primary, false: theme.color.bg.disabled }}
        thumbColor={theme.color.bg.surface}
      />
    </View>
  );
}

const styles = StyleSheet.create({
  row: {
    minHeight: theme.size.touch.comfortable,
    flexDirection: 'row',
    alignItems: 'center',
    gap: theme.space[3],
  },
  label: { flex: 1, gap: theme.space[1] },
});
