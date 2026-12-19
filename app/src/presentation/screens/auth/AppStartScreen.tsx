import { ActivityIndicator, StyleSheet, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import { brand } from '@brand';

import {
  AppText,
  BrandSymbol,
  InstitutionLogo,
  StateBlock,
  StateScreen,
} from '@/presentation/components';
import { t } from '@/presentation/i18n';
import { theme } from '@/presentation/theme';

export type AppStartStatus = 'checking' | 'checkFailed' | 'offline';

export interface AppStartScreenProps {
  status: AppStartStatus;
  supportCode?: string;
  onRetry: () => void;
}

export function AppStartScreen({ status, supportCode, onRetry }: AppStartScreenProps) {
  if (status === 'offline') {
    return (
      <StateScreen
        kind="offline"
        title={t.offline.title}
        description={t.offline.text}
        actionLabel={t.states.retry}
        onAction={onRetry}
      />
    );
  }

  return (
    <SafeAreaView style={styles.safeArea}>
      <View style={styles.content}>
        {brand ? (
          <View style={styles.signature}>
            <InstitutionLogo width={240} height={76} />
          </View>
        ) : (
          <BrandSymbol size={96} />
        )}
        {status === 'checking' ? (
          <View style={styles.checking} accessibilityLiveRegion="polite">
            <ActivityIndicator size="large" color={theme.color.action.primary} />
            <AppText variant="bodyMd" tone="secondary">
              {t.auth.checking}
            </AppText>
          </View>
        ) : (
          <StateBlock
            kind="error"
            title={t.auth.checkFailedTitle}
            description={t.auth.checkFailedText}
            code={supportCode}
            actionLabel={t.states.retry}
            onAction={onRetry}
          />
        )}
      </View>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: theme.color.bg.surface },
  content: {
    flex: 1,
    alignItems: 'center',
    justifyContent: 'center',
    gap: theme.space[4],
    paddingHorizontal: theme.space[4],
  },
  checking: { alignItems: 'center', gap: theme.space[4] },
  signature: { marginBottom: theme.space[4] },
});
