import { useState } from 'react';
import { StyleSheet, TextInput, View } from 'react-native';
import { KeyboardAwareScrollView } from 'react-native-keyboard-controller';
import { SafeAreaView } from 'react-native-safe-area-context';

import { brand } from '@brand';

import {
  AppText,
  Banner,
  BrandSymbol,
  Button,
  GoogleLogo,
  InstitutionLogo,
} from '@/presentation/components';
import { t } from '@/presentation/i18n';
import { theme } from '@/presentation/theme';
import type { SignInError } from '@/services/session';

export interface LoginScreenProps {
  signingIn: boolean;
  error: SignInError | null;
  online: boolean;
  allowedEmailDomain: string | null;
  campusName: string | null;
  appVersion: string;
  onSignIn: () => void;
  onEmulatorSignIn?: (email: string) => void;
  onOpenDiagnostics?: () => void;
}

export function LoginScreen({
  signingIn,
  error,
  online,
  allowedEmailDomain,
  campusName,
  appVersion,
  onSignIn,
  onEmulatorSignIn,
  onOpenDiagnostics,
}: LoginScreenProps) {
  const [emulatorEmail, setEmulatorEmail] = useState('');

  return (
    <SafeAreaView style={styles.safeArea} edges={['top', 'bottom']}>
      <KeyboardAwareScrollView
        bottomOffset={theme.space[4]}
        contentContainerStyle={styles.content}
        keyboardShouldPersistTaps="handled"
      >
        {online ? null : <Banner kind="offline" text={t.auth.offlineSignIn} />}
        {brand ? <InstitutionLogo width={240} height={76} /> : <BrandSymbol size={56} />}
        <View style={styles.heading}>
          <AppText variant="display" accessibilityRole="header">
            {t.appName}
          </AppText>
          {campusName && !brand ? (
            <AppText variant="titleMd" tone="secondary">
              {campusName}
            </AppText>
          ) : null}
          <AppText variant="bodyMd" tone="secondary">
            {t.auth.tagline}
          </AppText>
        </View>

        {error ? (
          <View style={styles.error} accessibilityRole="alert" accessibilityLiveRegion="polite">
            <AppText variant="bodySm" tone="error">
              {t.auth.signInErrors[error]}
            </AppText>
          </View>
        ) : null}

        <View style={styles.signIn}>
          <Button
            testID="google-sign-in"
            variant="secondary"
            label={t.auth.signInWithGoogle}
            icon={<GoogleLogo />}
            loading={signingIn}
            disabled={!online}
            accessibilityHint={online ? undefined : t.offline.writeDisabled}
            onPress={onSignIn}
          />
          <AppText variant="bodySm" tone="secondary" style={styles.center}>
            {allowedEmailDomain
              ? t.auth.institutionalHint(allowedEmailDomain)
              : t.auth.institutionalHintGeneric}
          </AppText>
          <AppText variant="caption" tone="tertiary" style={styles.center}>
            {t.auth.version(appVersion)}
          </AppText>
        </View>

        {onEmulatorSignIn ? (
          <View style={styles.dev}>
            <AppText variant="labelSm" tone="secondary">
              {t.auth.emulator.title}
            </AppText>
            <TextInput
              testID="emulator-email"
              accessibilityLabel={t.auth.emulator.emailLabel}
              placeholder={t.auth.emulator.emailLabel}
              placeholderTextColor={theme.color.text.tertiary}
              value={emulatorEmail}
              onChangeText={setEmulatorEmail}
              autoCapitalize="none"
              autoCorrect={false}
              keyboardType="email-address"
              style={styles.input}
            />
            <Button
              variant="tertiary"
              label={t.auth.emulator.submit}
              disabled={signingIn || emulatorEmail.trim() === ''}
              onPress={() => onEmulatorSignIn(emulatorEmail)}
            />
          </View>
        ) : null}

        {onOpenDiagnostics ? (
          <Button
            variant="tertiary"
            label={t.actions.openDiagnostics}
            onPress={onOpenDiagnostics}
          />
        ) : null}
      </KeyboardAwareScrollView>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: theme.color.bg.surface },
  content: {
    flexGrow: 1,
    paddingHorizontal: theme.space[6],
    paddingTop: theme.space[12],
    paddingBottom: theme.space[8],
    gap: theme.space[4],
  },
  heading: { gap: theme.space[2], marginTop: theme.space[4] },
  signIn: { gap: theme.space[3] },
  error: {
    padding: theme.space[3],
    borderRadius: theme.radius.md,
    backgroundColor: theme.color.feedback.error.bg,
  },
  center: { textAlign: 'center' },
  dev: {
    gap: theme.space[2],
    padding: theme.space[4],
    borderRadius: theme.radius.lg,
    borderWidth: 1,
    borderStyle: 'dashed',
    borderColor: theme.color.border.input,
  },
  input: {
    ...theme.type.body.md,
    minHeight: theme.size.touch.comfortable,
    paddingHorizontal: theme.space[3],
    borderRadius: theme.radius.md,
    borderWidth: 1,
    borderColor: theme.color.border.input,
    color: theme.color.text.primary,
  },
});
