import { ActivityIndicator, StyleSheet, View } from 'react-native';

import { HealthCheckError, type HealthErrorKind, type HealthStatus } from '@/data/api/health';
import { AppText, Button, ScreenContainer, StateBlock } from '@/presentation/components';
import { useHealth } from '@/presentation/hooks/useHealth';
import { t } from '@/presentation/i18n';
import { theme } from '@/presentation/theme';
import { appConfig, type AppConfig } from '@/services/config';

const errorText: Record<HealthErrorKind, string> = {
  'not-configured': t.diagnostics.errorNotConfigured,
  network: t.diagnostics.errorNetwork,
  timeout: t.diagnostics.errorTimeout,
  'invalid-response': t.diagnostics.errorInvalidResponse,
  http: t.diagnostics.errorHttp,
};

function errorCode(error: unknown): string {
  if (error instanceof HealthCheckError) {
    const status = error.httpStatus ?? error.kind.toUpperCase().replace(/-/g, '_');
    return `ERR-${status}-HEALTH`;
  }
  return 'ERR-UNKNOWN-HEALTH';
}

function Row({ label, value }: { label: string; value: string }) {
  return (
    <View style={styles.row} accessible accessibilityLabel={`${label}: ${value}`}>
      <AppText variant="bodySm" tone="secondary">
        {label}
      </AppText>
      <AppText variant="bodyStrong" selectable>
        {value}
      </AppText>
    </View>
  );
}

function upDown(value: HealthStatus['status']): string {
  return value === 'UP' ? t.diagnostics.up : t.diagnostics.down;
}

export interface DiagnosticsScreenProps {
  config?: AppConfig;
}

export function DiagnosticsScreen({ config = appConfig }: DiagnosticsScreenProps) {
  const health = useHealth(config.apiUrl);

  return (
    <ScreenContainer>
      <AppText variant="bodyMd" tone="secondary">
        {t.diagnostics.description}
      </AppText>

      <View style={styles.card}>
        <Row label={t.diagnostics.apiUrl} value={config.apiUrl ?? t.diagnostics.apiUrlMissing} />
        <Row label={t.diagnostics.variant} value={config.appVariant} />
        <Row
          label={t.diagnostics.firebase}
          value={config.firebaseEnabled ? t.diagnostics.enabled : t.diagnostics.disabled}
        />
      </View>

      {health.isPending ? (
        <View style={styles.loading} accessibilityLiveRegion="polite">
          <ActivityIndicator color={theme.color.action.primary} />
          <AppText variant="bodyMd" tone="secondary">
            {t.diagnostics.checking}
          </AppText>
        </View>
      ) : null}

      {health.isError ? (
        <StateBlock
          kind="error"
          title={t.diagnostics.errorTitle}
          description={
            health.error instanceof HealthCheckError
              ? errorText[health.error.kind]
              : t.diagnostics.errorNetwork
          }
          code={errorCode(health.error)}
          actionLabel={t.states.retry}
          onAction={() => void health.refetch()}
        />
      ) : null}

      {health.isSuccess ? (
        <>
          <View style={styles.card} accessibilityLiveRegion="polite">
            <Row label={t.diagnostics.status} value={upDown(health.data.status)} />
            <Row label={t.diagnostics.database} value={upDown(health.data.firestore)} />
            <Row label={t.diagnostics.version} value={health.data.version} />
            <Row label={t.diagnostics.serverTime} value={health.data.time} />
          </View>
          <Button
            variant="secondary"
            label={t.diagnostics.checkAgain}
            loading={health.isFetching}
            onPress={() => void health.refetch()}
          />
        </>
      ) : null}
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
    gap: theme.space[3],
  },
  row: { gap: theme.space[1] },
  loading: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: theme.space[3],
    paddingVertical: theme.space[4],
  },
});
