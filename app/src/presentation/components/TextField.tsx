import CircleAlert from 'lucide-react-native/icons/circle-alert';
import Lock from 'lucide-react-native/icons/lock';
import { useState } from 'react';
import { Pressable, StyleSheet, TextInput, View, type TextInputProps } from 'react-native';

import { theme } from '@/presentation/theme';

import { AppText } from './AppText';

export interface TextFieldProps {
  label: string;
  value: string;
  onChangeText?: (text: string) => void;
  error?: string | null;
  helper?: string | null;
  action?: { label: string; onPress: () => void } | null;
  locked?: boolean;
  disabled?: boolean;
  testID?: string;
  multiline?: boolean;
  counter?: string;
  inputProps?: Pick<
    TextInputProps,
    | 'autoCapitalize'
    | 'autoComplete'
    | 'autoCorrect'
    | 'keyboardType'
    | 'maxLength'
    | 'placeholder'
    | 'textContentType'
  >;
}

export function TextField({
  label,
  value,
  onChangeText,
  error,
  helper,
  action,
  locked = false,
  disabled = false,
  testID,
  multiline = false,
  counter,
  inputProps,
}: TextFieldProps) {
  const [focused, setFocused] = useState(false);
  const editable = !locked && !disabled;
  const iconStyle = multiline ? styles.iconTop : undefined;

  return (
    <View style={styles.field}>
      <AppText variant="labelMd">{label}</AppText>
      <View
        style={[
          styles.box,
          multiline ? styles.boxMultiline : null,
          locked || disabled ? styles.boxLocked : null,
          focused ? styles.boxFocused : null,
          error ? styles.boxError : null,
        ]}
      >
        <TextInput
          testID={testID}
          accessibilityLabel={label}
          accessibilityHint={error ?? helper ?? undefined}
          accessibilityState={{ disabled: !editable }}
          value={value}
          onChangeText={onChangeText}
          editable={editable}
          onFocus={() => setFocused(true)}
          onBlur={() => setFocused(false)}
          maxFontSizeMultiplier={theme.fontScale.maxMultiplier}
          placeholderTextColor={theme.color.text.tertiary}
          style={[
            styles.input,
            multiline && styles.inputMultiline,
            !editable && styles.inputLocked,
          ]}
          multiline={multiline}
          {...inputProps}
        />
        {locked ? (
          <Lock size={theme.size.icon.md} color={theme.color.text.secondary} style={iconStyle} />
        ) : error ? (
          <CircleAlert size={theme.size.icon.md} color={theme.color.text.error} style={iconStyle} />
        ) : null}
      </View>
      {counter ? (
        <View style={styles.counterRow} testID={testID ? `${testID}-message` : undefined}>
          <View style={styles.messageText}>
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
          <AppText variant="labelSm" tone={error ? 'error' : 'secondary'}>
            {counter}
          </AppText>
        </View>
      ) : (
        <View style={styles.footer} testID={testID ? `${testID}-message` : undefined}>
          {error ? (
            <AppText variant="bodySm" tone="error" accessibilityLiveRegion="polite">
              {error}
            </AppText>
          ) : helper ? (
            <AppText variant="bodySm" tone="secondary">
              {helper}
            </AppText>
          ) : null}
          {action ? (
            <Pressable
              accessibilityRole="button"
              onPress={action.onPress}
              hitSlop={fieldLineHitSlop}
              style={styles.action}
            >
              <AppText variant="labelMd" tone="link">
                {action.label}
              </AppText>
            </Pressable>
          ) : null}
        </View>
      )}
    </View>
  );
}

export const fieldMessageLine = {
  marginTop: -theme.space[1],
  minHeight: theme.type.body.sm.lineHeight,
} as const;

export const fieldLineHitSlop = { top: 4, bottom: 20, left: 12, right: 12 } as const;

const styles = StyleSheet.create({
  field: { gap: theme.space[2] },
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
  boxLocked: {
    backgroundColor: theme.color.bg.surfacePressed,
    borderColor: theme.color.border.subtle,
  },
  boxFocused: { borderColor: theme.color.border.focus, borderWidth: 2 },
  boxError: { borderColor: theme.color.text.error, borderWidth: 2 },
  input: {
    ...theme.type.body.md,
    flex: 1,
    color: theme.color.text.primary,
    paddingVertical: theme.space[3],
  },
  boxMultiline: { minHeight: 112, alignItems: 'flex-start' },
  inputMultiline: { minHeight: 112 - 2, textAlignVertical: 'top' },
  inputLocked: { color: theme.color.text.secondary },
  footer: { ...fieldMessageLine, gap: theme.space[1] },
  counterRow: {
    ...fieldMessageLine,
    flexDirection: 'row',
    alignItems: 'flex-start',
    gap: theme.space[2],
  },
  messageText: { flex: 1 },
  iconTop: { marginTop: theme.space[3] },
  action: { alignSelf: 'flex-start' },
});
