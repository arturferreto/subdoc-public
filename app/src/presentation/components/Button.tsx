import type { ReactNode } from 'react';
import { ActivityIndicator, Pressable, StyleSheet, View, type ViewStyle } from 'react-native';

import { theme } from '@/presentation/theme';

import { AppText } from './AppText';

export type ButtonVariant =
  'primary' | 'secondary' | 'tertiary' | 'destructive' | 'destructiveText';

export interface ButtonProps {
  label: string;
  onPress: () => void;
  variant?: ButtonVariant;
  disabled?: boolean;
  loading?: boolean;
  compact?: boolean;
  icon?: ReactNode;
  accessibilityLabel?: string;
  accessibilityHint?: string;
  testID?: string;
}

const filled: Record<ButtonVariant, ViewStyle> = {
  primary: { backgroundColor: theme.color.action.primary },
  secondary: {
    backgroundColor: theme.color.bg.surface,
    borderWidth: 1,
    borderColor: theme.color.border.input,
  },
  tertiary: { backgroundColor: 'transparent' },
  destructive: { backgroundColor: theme.color.action.destructive },
  destructiveText: { backgroundColor: 'transparent' },
};

const pressed: Record<ButtonVariant, ViewStyle> = {
  primary: { backgroundColor: theme.color.action.primaryPressed },
  secondary: { backgroundColor: theme.color.bg.surfacePressed },
  tertiary: { backgroundColor: theme.color.bg.surfacePressed },
  destructive: { backgroundColor: theme.color.action.destructivePressed },
  destructiveText: { backgroundColor: theme.color.bg.surfacePressed },
};

const labelColor: Record<ButtonVariant, string> = {
  primary: theme.color.action.onPrimary,
  secondary: theme.color.text.primary,
  tertiary: theme.color.text.link,
  destructive: theme.color.action.onPrimary,
  destructiveText: theme.color.action.destructivePressed,
};

const onFill = new Set<ButtonVariant>(['primary', 'destructive']);

export function Button({
  label,
  onPress,
  variant = 'primary',
  disabled = false,
  loading = false,
  compact = false,
  icon,
  accessibilityLabel = label,
  accessibilityHint,
  testID,
}: ButtonProps) {
  const inactive = disabled || loading;

  return (
    <Pressable
      testID={testID}
      accessibilityRole="button"
      accessibilityLabel={accessibilityLabel}
      accessibilityHint={accessibilityHint}
      accessibilityState={{ disabled: inactive, busy: loading }}
      disabled={inactive}
      onPress={onPress}
      style={({ pressed: isPressed }) => [
        styles.base,
        compact && styles.compact,
        filled[variant],
        isPressed && pressed[variant],
        disabled && onFill.has(variant) && styles.disabledFill,
      ]}
    >
      <View style={styles.content}>
        {loading ? (
          <ActivityIndicator
            size="small"
            color={onFill.has(variant) ? theme.color.action.onPrimary : theme.color.action.primary}
          />
        ) : (
          icon
        )}
        <AppText
          variant="labelMd"
          style={{ color: disabled && !loading ? theme.color.text.disabled : labelColor[variant] }}
        >
          {label}
        </AppText>
      </View>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  base: {
    minHeight: theme.size.touch.comfortable,
    borderRadius: theme.radius.md,
    paddingHorizontal: theme.space[5],
    alignItems: 'center',
    justifyContent: 'center',
  },
  compact: { alignSelf: 'center' },
  content: { flexDirection: 'row', alignItems: 'center', gap: theme.space[3] },
  disabledFill: { backgroundColor: theme.color.bg.disabled },
});
