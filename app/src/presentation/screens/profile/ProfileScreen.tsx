import Bell from 'lucide-react-native/icons/bell';
import { useState, type ReactNode } from 'react';
import { ScrollView, StyleSheet, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';

import { brand } from '@brand';

import type { Me } from '@/domain/models/me';
import {
  AppText,
  Avatar,
  Banner,
  Button,
  Dialog,
  InstitutionLogo,
  ListCard,
  ListRow,
  OfflineBanner,
  RoleBadge,
} from '@/presentation/components';
import { formatInstantDate } from '@/presentation/format/date-time';
import { t } from '@/presentation/i18n';
import { theme } from '@/presentation/theme';

export interface ProfileScreenProps {
  me: Me;
  appVersion: string;
  offline: boolean;
  onSignOut: () => Promise<void>;
  onOpenDiagnostics?: () => void;
  notificationsAllowed: boolean | null;
  onOpenNotificationSettings: () => void;
  onOpenTerms: () => void;
  achievements?: ReactNode;
}

export function ProfileScreen({
  me,
  appVersion,
  offline,
  onSignOut,
  onOpenDiagnostics,
  notificationsAllowed,
  onOpenNotificationSettings,
  onOpenTerms,
  achievements,
}: ProfileScreenProps) {
  const notificationsOff = notificationsAllowed === false;
  const [confirming, setConfirming] = useState(false);
  const [signingOut, setSigningOut] = useState(false);

  async function confirmSignOut() {
    setSigningOut(true);
    try {
      await onSignOut();
    } finally {
      setSigningOut(false);
      setConfirming(false);
    }
  }

  return (
    <SafeAreaView style={styles.safeArea} edges={['top']}>
      {offline ? <OfflineBanner /> : null}
      <ScrollView contentContainerStyle={styles.content}>
        <AppText variant="titleLg" accessibilityRole="header">
          {t.screens.profile}
        </AppText>

        <View style={styles.identity}>
          <Avatar name={me.name} photoUrl={me.photoUrl} size={72} />
          <AppText variant="titleLg" style={styles.center}>
            {me.name}
          </AppText>
          <AppText variant="bodySm" tone="secondary" style={styles.center} selectable>
            {me.email}
          </AppText>
          <RoleBadge role={me.role} />
        </View>
        {achievements}
        {notificationsOff ? (
          <Banner
            kind="warning"
            text={t.push.offText}
            action={{ label: t.push.openSettings, onPress: onOpenNotificationSettings }}
          />
        ) : null}
        <ListCard>
          <ListRow
            testID="open-notification-settings"
            icon={Bell}
            title={t.push.item}
            subtitle={notificationsOff ? t.push.itemOff : t.push.itemOn}
            onPress={onOpenNotificationSettings}
          />
          <ListRow
            testID="open-terms"
            title={t.termsOfUse.title}
            subtitle={
              me.termsAcceptance
                ? t.termsOfUse.profileAccepted(
                    formatInstantDate(new Date(me.termsAcceptance.acceptedAt)),
                    me.termsAcceptance.version,
                  )
                : undefined
            }
            onPress={onOpenTerms}
          />
        </ListCard>

        <Button
          variant="destructiveText"
          label={t.profile.signOut}
          onPress={() => setConfirming(true)}
        />
        {onOpenDiagnostics ? (
          <Button
            variant="tertiary"
            label={t.actions.openDiagnostics}
            onPress={onOpenDiagnostics}
          />
        ) : null}
        {brand ? (
          <View testID="profile-brand" style={styles.brand}>
            <InstitutionLogo width={176} height={56} />
          </View>
        ) : null}
        <AppText variant="caption" tone="tertiary" style={styles.center}>
          {t.auth.version(appVersion)}
        </AppText>
      </ScrollView>

      <Dialog
        visible={confirming}
        title={t.profile.signOutTitle}
        text={t.profile.signOutText}
        confirmLabel={t.profile.signOutConfirm}
        cancelLabel={t.profile.signOutCancel}
        confirmVariant="destructive"
        confirmLoading={signingOut}
        onConfirm={() => void confirmSignOut()}
        onCancel={() => setConfirming(false)}
      />
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: theme.color.bg.canvas },
  content: { padding: theme.space[4], gap: theme.space[4] },
  identity: { alignItems: 'center', gap: theme.space[2] },
  center: { textAlign: 'center' },
  brand: {
    alignItems: 'center',
    padding: theme.space[4],
    borderRadius: theme.radius.lg,
    backgroundColor: theme.color.bg.surface,
  },
});
