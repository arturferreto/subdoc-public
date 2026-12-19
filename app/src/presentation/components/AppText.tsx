import { StyleSheet, Text, type TextProps } from 'react-native';

import { theme, type TypeToken } from '@/presentation/theme';

type Variant =
  | 'display'
  | 'titleLg'
  | 'titleMd'
  | 'bodyMd'
  | 'bodyStrong'
  | 'bodySm'
  | 'labelMd'
  | 'labelSm'
  | 'overline'
  | 'caption';

type Tone = 'primary' | 'secondary' | 'tertiary' | 'error' | 'link' | 'onPrimary';

const variants: Record<Variant, TypeToken> = {
  display: theme.type.display,
  titleLg: theme.type.title.lg,
  titleMd: theme.type.title.md,
  bodyMd: theme.type.body.md,
  bodyStrong: theme.type.body.strong,
  bodySm: theme.type.body.sm,
  labelMd: theme.type.label.md,
  labelSm: theme.type.label.sm,
  overline: theme.type.overline,
  caption: theme.type.caption,
};

const tones: Record<Tone, string> = {
  primary: theme.color.text.primary,
  secondary: theme.color.text.secondary,
  tertiary: theme.color.text.tertiary,
  error: theme.color.text.error,
  link: theme.color.text.link,
  onPrimary: theme.color.text.onPrimary,
};

export interface AppTextProps extends TextProps {
  variant?: Variant;
  tone?: Tone;
}

export function AppText({ variant = 'bodyMd', tone = 'primary', style, ...rest }: AppTextProps) {
  return (
    <Text
      maxFontSizeMultiplier={theme.fontScale.maxMultiplier}
      {...rest}
      style={[variants[variant], { color: tones[tone] }, styles.base, style]}
    />
  );
}

const styles = StyleSheet.create({
  base: { includeFontPadding: false },
});
