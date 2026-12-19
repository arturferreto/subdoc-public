import { ActivityIndicator, StyleSheet, View } from 'react-native';
import { KeyboardAwareScrollView, KeyboardStickyView } from 'react-native-keyboard-controller';
import { SafeAreaView } from 'react-native-safe-area-context';

import type { DeactivationImpact } from '@/domain/models/user';
import {
  AppText,
  Banner,
  Button,
  Dialog,
  OfflineBanner,
  SegmentedControl,
  SwitchRow,
  TextField,
} from '@/presentation/components';
import { formatLastAccess } from '@/presentation/format/date-time';
import { useStickyFooter } from '@/presentation/hooks/useStickyFooter';
import { roleLabel, t } from '@/presentation/i18n';
import { theme } from '@/presentation/theme';

import type { FormDialog, UserFormModel } from './useUserFormModel';

export interface UserFormScreenProps {
  mode: 'create' | 'edit';
  model: UserFormModel;
  offline: boolean;
}

function impactLines(impact: DeactivationImpact, name: string): string[] {
  const lines: string[] = [];
  if (impact.requesterOpenCount > 0) {
    lines.push(t.users.deactivateRequesterOpen(impact.requesterOpenCount, name));
  }
  const kept = impact.requesterPastKeptCount + impact.substitutePastKeptCount;
  if (kept > 0) {
    lines.push(t.users.deactivateKept(kept));
  }
  if (impact.substituteOpenCount > 0) {
    lines.push(t.users.deactivateSubstituteOpen(impact.substituteOpenCount, name));
  }
  if (impact.dependentsFlaggedCount > 0) {
    lines.push(t.users.deactivateDependents(impact.dependentsFlaggedCount, name));
  }
  return lines;
}

function ImpactSummary({
  dialog,
  name,
}: {
  dialog: Extract<FormDialog, { type: 'deactivate' }>;
  name: string;
}) {
  if (dialog.impactFailed) {
    return (
      <AppText variant="bodySm" tone="error">
        {t.users.deactivateImpactError}
      </AppText>
    );
  }
  if (!dialog.impact) {
    return <ActivityIndicator color={theme.color.action.primary} />;
  }
  const lines = impactLines(dialog.impact, name);
  if (lines.length === 0) {
    return null;
  }
  return (
    <>
      <View style={styles.impactBox}>
        {lines.map((line) => (
          <AppText key={line} variant="bodySm" style={styles.impactLine}>
            {`• ${line}`}
          </AppText>
        ))}
      </View>
      <AppText variant="bodySm" tone="secondary">
        {t.users.deactivateNotice}
      </AppText>
    </>
  );
}

export function UserFormScreen({ mode, model, offline }: UserFormScreenProps) {
  const { values, base, dialog } = model;
  const editing = mode === 'edit';
  const writeDisabled = offline || model.saving;

  const footer = useStickyFooter();

  return (
    <SafeAreaView style={styles.safeArea} edges={['bottom']}>
      {offline ? <OfflineBanner /> : null}
      <KeyboardAwareScrollView
        bottomOffset={footer.bottomOffset}
        contentContainerStyle={styles.content}
        keyboardShouldPersistTaps="handled"
      >
        {model.banner ? <Banner kind="error" text={model.banner} /> : null}

        <TextField
          testID="user-name"
          label={t.users.nameLabel}
          value={values.name}
          onChangeText={model.setName}
          error={model.nameError}
          inputProps={{ autoCapitalize: 'words', maxLength: 120 }}
        />

        <TextField
          testID="user-email"
          label={t.users.emailLabel}
          value={values.email}
          onChangeText={editing ? undefined : model.setEmail}
          locked={editing}
          error={model.emailError}
          helper={editing ? t.users.emailLocked : t.users.emailHelpCreate}
          action={model.emailAction}
          inputProps={{
            autoCapitalize: 'none',
            autoCorrect: false,
            keyboardType: 'email-address',
            maxLength: 254,
          }}
        />

        <View style={styles.group}>
          <AppText variant="labelMd">{t.users.roleLabel}</AppText>
          <SegmentedControl
            label={t.users.roleLabel}
            value={values.role}
            onChange={model.setRole}
            options={[
              { value: 'TEACHER', label: roleLabel.TEACHER, disabled: model.lastAdmin },
              { value: 'ADMIN', label: roleLabel.ADMIN },
            ]}
          />
          {model.lastAdmin ? (
            <AppText variant="bodySm" tone="secondary">
              {t.users.lastAdmin}
            </AppText>
          ) : null}
        </View>

        <SwitchRow
          testID="user-active"
          label={t.users.activeLabel}
          value={values.isActive}
          onValueChange={model.setActive}
          disabled={model.lastAdmin}
        />

        {editing && base ? (
          <View style={styles.group}>
            <AppText variant="labelMd">{t.users.accessLabel}</AppText>
            <AppText variant="caption" tone="secondary">
              {base.lastLoginAt
                ? t.users.accessLastLogin(formatLastAccess(base.lastLoginAt))
                : t.users.neverSignedIn}
              {base.linked ? '' : ` · ${t.users.accessWaiting}`}
            </AppText>
            {model.canReset ? (
              <>
                <AppText variant="caption" tone="tertiary">
                  {t.users.accessHelp}
                </AppText>
                <Button
                  variant="tertiary"
                  label={t.users.resetAccess}
                  onPress={model.requestReset}
                  disabled={writeDisabled}
                />
              </>
            ) : null}
          </View>
        ) : null}

        {editing && base && !model.lastAdmin ? (
          base.isActive ? (
            <Button
              variant="destructiveText"
              label={t.users.deactivateUser}
              onPress={model.deactivate}
              disabled={writeDisabled}
            />
          ) : (
            <Button
              variant="tertiary"
              label={t.users.reactivateUser}
              onPress={model.reactivate}
              disabled={writeDisabled}
            />
          )
        ) : null}
      </KeyboardAwareScrollView>

      <KeyboardStickyView style={styles.footer} offset={footer.offset} onLayout={footer.onLayout}>
        <Button
          testID="user-save"
          label={t.users.save}
          onPress={model.submit}
          loading={model.saving && !dialog}
          disabled={offline}
          accessibilityHint={offline ? t.offline.writeDisabled : undefined}
        />
      </KeyboardStickyView>

      {dialog?.type === 'role' && base ? (
        <Dialog
          visible
          title={
            dialog.role === 'ADMIN'
              ? t.users.makeAdminTitle(base.name)
              : t.users.makeTeacherTitle(base.name)
          }
          text={dialog.role === 'ADMIN' ? t.users.makeAdminText : t.users.makeTeacherText}
          confirmLabel={
            dialog.role === 'ADMIN' ? t.users.makeAdminConfirm : t.users.makeTeacherConfirm
          }
          cancelLabel={t.users.back}
          confirmLoading={model.saving}
          onConfirm={model.confirmDialog}
          onCancel={model.cancelDialog}
        />
      ) : null}

      {dialog?.type === 'deactivate' && base ? (
        <Dialog
          visible
          title={t.users.deactivateTitle(base.name)}
          text={t.users.deactivateLoss(base.name)}
          confirmLabel={t.users.deactivateConfirm}
          cancelLabel={t.users.back}
          confirmVariant="destructive"
          confirmLoading={model.saving}
          onConfirm={model.confirmDialog}
          onCancel={model.cancelDialog}
        >
          <ImpactSummary dialog={dialog} name={base.name} />
        </Dialog>
      ) : null}

      {dialog?.type === 'reset' && base ? (
        <Dialog
          visible
          title={t.users.resetTitle(base.name)}
          text={t.users.resetText}
          confirmLabel={t.users.resetAccess}
          cancelLabel={t.users.back}
          confirmLoading={model.saving}
          onConfirm={model.confirmDialog}
          onCancel={model.cancelDialog}
        />
      ) : null}
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: theme.color.bg.canvas },
  content: { padding: theme.space[4], gap: theme.space[4] },
  group: { gap: theme.space[2] },
  footer: {
    paddingVertical: theme.space[3],
    paddingHorizontal: theme.space[4],
    backgroundColor: theme.color.bg.surface,
    borderTopWidth: 1,
    borderTopColor: theme.color.border.subtle,
  },
  impactBox: {
    gap: theme.space[2],
    padding: theme.space[3],
    borderRadius: theme.radius.md,
    backgroundColor: theme.color.feedback.warning.bg,
  },
  impactLine: { color: theme.color.feedback.warning.fg },
});
