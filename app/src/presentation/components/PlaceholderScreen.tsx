import type { ReactNode } from 'react';
import { StyleSheet, View } from 'react-native';

import { t } from '@/presentation/i18n';
import { theme } from '@/presentation/theme';

import { AppText } from './AppText';
import { ScreenContainer } from './ScreenContainer';

export interface PlaceholderScreenProps {
  title: string;
  screenId: string;
  children?: ReactNode;
}

export function PlaceholderScreen({ title, screenId, children }: PlaceholderScreenProps) {
  return (
    <ScreenContainer>
      <View style={styles.card}>
        <AppText variant="overline" tone="secondary">
          {screenId}
        </AppText>
        <AppText variant="titleLg" accessibilityRole="header">
          {title}
        </AppText>
        <AppText variant="bodySm" tone="secondary">
          {t.placeholder.comingSoon}
        </AppText>
      </View>
      {children}
    </ScreenContainer>
  );
}

const styles = StyleSheet.create({
  card: {
    backgroundColor: theme.color.bg.surface,
    borderRadius: theme.radius.lg,
    borderWidth: 1,
    borderColor: theme.color.border.subtle,
    padding: theme.space[4],
    gap: theme.space[2],
    ...theme.elevation[1],
  },
});
