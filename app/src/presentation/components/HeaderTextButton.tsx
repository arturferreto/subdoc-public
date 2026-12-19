import { Pressable, StyleSheet } from 'react-native';

import { theme } from '@/presentation/theme';

import { AppText } from './AppText';

export interface HeaderTextButtonProps {
  label: string;
  accessibilityLabel?: string;
  onPress: () => void;
  disabled?: boolean;
}

export function HeaderTextButton({
  label,
  accessibilityLabel,
  onPress,
  disabled = false,
}: HeaderTextButtonProps) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={accessibilityLabel ?? label}
      accessibilityState={{ disabled }}
      disabled={disabled}
      onPress={onPress}
      hitSlop={12}
      style={styles.button}
    >
      <AppText variant="labelMd" tone={disabled ? 'tertiary' : 'link'}>
        {label}
      </AppText>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  button: { minHeight: theme.size.touch.min, justifyContent: 'center' },
});
