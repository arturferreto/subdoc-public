import { ActivityIndicator, StyleSheet, View } from 'react-native';

import { AppText } from '@/presentation/components';
import { t } from '@/presentation/i18n';
import { theme } from '@/presentation/theme';

export function ImpactLine({
  impact,
  failed,
  text,
}: {
  impact: number | null;
  failed: boolean;
  text: (count: number) => string;
}) {
  if (failed) {
    return (
      <AppText variant="bodySm" tone="error">
        {t.catalog.impactError}
      </AppText>
    );
  }
  if (impact === null) {
    return (
      <View style={styles.impactLoading} accessibilityLiveRegion="polite">
        <ActivityIndicator color={theme.color.action.primary} />
        <AppText variant="bodySm" tone="secondary">
          {t.catalog.impactLoading}
        </AppText>
      </View>
    );
  }
  if (impact === 0) {
    return null;
  }
  return (
    <View style={styles.impactBox}>
      <AppText variant="bodySm" style={styles.impactText}>
        {text(impact)}
      </AppText>
    </View>
  );
}

const styles = StyleSheet.create({
  impactLoading: { flexDirection: 'row', alignItems: 'center', gap: theme.space[2] },
  impactBox: {
    padding: theme.space[3],
    borderRadius: theme.radius.md,
    backgroundColor: theme.color.feedback.warning.bg,
  },
  impactText: { color: theme.color.feedback.warning.fg },
});
