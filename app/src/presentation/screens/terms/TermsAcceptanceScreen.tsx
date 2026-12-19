import { useEffect, useState } from 'react';
import { BackHandler, ScrollView, StyleSheet, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import { ApiError } from '@/domain/errors';
import { TERMS_VERSION } from '@/domain/models/terms';
import { AppText, Banner, Button, Dialog } from '@/presentation/components';
import { messageForCode, t } from '@/presentation/i18n';
import type { TermsSection } from '@/presentation/i18n/terms-of-use';
import { theme } from '@/presentation/theme';

import { TermsDocument } from './TermsDocument';

export interface TermsAcceptanceScreenProps {
  newVersion: boolean;
  online: boolean;
  sections: TermsSection[];
  onAccept: () => Promise<void>;
  onSignOut: () => Promise<void>;
}

export function TermsAcceptanceScreen({
  newVersion,
  online,
  sections,
  onAccept,
  onSignOut,
}: TermsAcceptanceScreenProps) {
  const [accepting, setAccepting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [confirming, setConfirming] = useState(false);
  const [signingOut, setSigningOut] = useState(false);

  useEffect(() => {
    const subscription = BackHandler.addEventListener('hardwareBackPress', () => {
      if (!accepting) {
        setConfirming(true);
      }
      return true;
    });
    return () => subscription.remove();
  }, [accepting]);

  async function accept() {
    setAccepting(true);
    setError(null);
    try {
      await onAccept();
    } catch (failure) {
      setError(
        failure instanceof ApiError && failure.code === 'RATE_LIMITED'
          ? messageForCode(failure.code)
          : t.termsOfUse.acceptError,
      );
    } finally {
      setAccepting(false);
    }
  }

  async function signOut() {
    setSigningOut(true);
    try {
      await onSignOut();
    } finally {
      setSigningOut(false);
      setConfirming(false);
    }
  }

  const problem = !online ? (
    <Banner kind="offline" text={t.termsOfUse.offline} />
  ) : error ? (
    <Banner kind="error" text={error} />
  ) : null;

  return (
    <SafeAreaView style={styles.safeArea} edges={['top', 'bottom']}>
      <AppText variant="titleLg" accessibilityRole="header" style={styles.title}>
        {t.termsOfUse.title}
      </AppText>
      {problem ? <View style={styles.problem}>{problem}</View> : null}
      <ScrollView
        style={styles.flex}
        contentContainerStyle={[styles.content, problem ? styles.afterProblem : null]}
      >
        {newVersion ? <Banner kind="info" text={t.termsOfUse.newVersion} /> : null}
        <AppText variant="labelMd" tone="secondary">
          {t.termsOfUse.version(TERMS_VERSION)}
        </AppText>
        <TermsDocument sections={sections} />
      </ScrollView>
      <View style={styles.actions}>
        <AppText variant="bodySm" tone="secondary">
          {t.termsOfUse.confirmation}
        </AppText>
        <Button
          testID="terms-accept"
          label={t.termsOfUse.accept}
          loading={accepting}
          disabled={!online}
          onPress={() => void accept()}
        />
        <Button
          testID="terms-decline"
          variant="tertiary"
          label={t.termsOfUse.decline}
          disabled={accepting}
          onPress={() => setConfirming(true)}
        />
      </View>

      <Dialog
        visible={confirming}
        title={t.termsOfUse.declineTitle}
        text={t.termsOfUse.declineText}
        confirmLabel={t.termsOfUse.declineConfirm}
        cancelLabel={t.termsOfUse.declineCancel}
        confirmLoading={signingOut}
        onConfirm={() => void signOut()}
        onCancel={() => setConfirming(false)}
      />
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: theme.color.bg.canvas },
  flex: { flex: 1 },
  title: { paddingHorizontal: theme.space[4], paddingVertical: 14 },
  problem: { paddingHorizontal: theme.space[4], paddingTop: theme.space[4] },
  content: {
    paddingHorizontal: theme.space[4],
    paddingTop: theme.space[4],
    paddingBottom: theme.space[6],
    gap: theme.space[3],
  },
  afterProblem: { paddingTop: theme.space[3] },
  actions: {
    gap: theme.space[3],
    paddingHorizontal: theme.space[4],
    paddingVertical: theme.space[3],
    backgroundColor: theme.color.bg.surface,
    borderTopWidth: 1,
    borderTopColor: theme.color.border.subtle,
  },
});
