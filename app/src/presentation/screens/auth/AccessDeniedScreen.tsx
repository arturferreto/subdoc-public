import CircleUser from 'lucide-react-native/icons/circle-user';
import { StyleSheet, View } from 'react-native';

import { AppText, Button, OfflineBanner, StateScreen } from '@/presentation/components';
import { t } from '@/presentation/i18n';
import { theme } from '@/presentation/theme';
import type { AccessDenialReason } from '@/services/session';

export interface AccessDeniedScreenProps {
  reason: AccessDenialReason;
  email: string | null;
  allowedEmailDomain: string | null;
  campusName: string | null;
  online: boolean;
  busy: boolean;
  onUseAnotherAccount: () => void;
  onRetry: () => void;
}

function textFor(
  reason: AccessDenialReason,
  allowedEmailDomain: string | null,
  campusName: string | null,
): string {
  if (reason === 'other-domain' && allowedEmailDomain) {
    return t.auth.otherDomainText(allowedEmailDomain);
  }
  if (reason === 'not-authorized' && campusName) {
    return t.auth.notAuthorizedText(campusName);
  }
  if (reason === 'inactive' && campusName) {
    return t.auth.inactiveText(campusName);
  }
  return t.auth.denied[reason].text;
}

export function AccessDeniedScreen({
  reason,
  email,
  allowedEmailDomain,
  campusName,
  online,
  busy,
  onUseAnotherAccount,
  onRetry,
}: AccessDeniedScreenProps) {
  const canRetry = reason === 'not-authorized';
  const inactive = !online || busy;
  const hint = online ? undefined : t.offline.writeDisabled;

  return (
    <StateScreen
      kind="locked"
      title={t.auth.denied[reason].title}
      description={textFor(reason, allowedEmailDomain, campusName)}
      banner={online ? null : <OfflineBanner />}
      actions={
        <>
          {canRetry ? (
            <Button
              label={t.states.retry}
              onPress={onRetry}
              disabled={inactive}
              accessibilityHint={hint}
            />
          ) : null}
          <Button
            variant="secondary"
            label={t.auth.useAnotherAccount}
            onPress={onUseAnotherAccount}
            disabled={inactive}
            accessibilityHint={hint}
          />
        </>
      }
    >
      {email ? (
        <View style={styles.account}>
          <CircleUser size={theme.size.icon.sm} color={theme.color.text.secondary} />
          <AppText variant="bodySm" tone="secondary" style={styles.accountText}>
            {t.auth.signedInAsLine(email)}
          </AppText>
        </View>
      ) : null}
    </StateScreen>
  );
}

const styles = StyleSheet.create({
  account: {
    alignSelf: 'center',
    maxWidth: '100%',
    flexDirection: 'row',
    alignItems: 'center',
    gap: theme.space[2],
    paddingVertical: theme.space[2],
    paddingHorizontal: theme.space[3],
    borderRadius: theme.radius.pill,
    backgroundColor: theme.color.bg.surfacePressed,
  },
  accountText: { flexShrink: 1, textAlign: 'center' },
});
