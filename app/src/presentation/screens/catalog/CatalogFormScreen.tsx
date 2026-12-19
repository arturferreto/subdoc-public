import type { ReactNode } from 'react';
import { StyleSheet } from 'react-native';
import { KeyboardAwareScrollView, KeyboardStickyView } from 'react-native-keyboard-controller';
import { SafeAreaView } from 'react-native-safe-area-context';

import type { CatalogItem } from '@/domain/models/academic';
import { Banner, Button, Dialog, OfflineBanner, SwitchRow } from '@/presentation/components';
import { useStickyFooter } from '@/presentation/hooks/useStickyFooter';
import { t } from '@/presentation/i18n';
import { theme } from '@/presentation/theme';

import type { CatalogFormModel, FormValues } from './useCatalogFormModel';
import { ImpactLine } from './ImpactLine';
import { ReviewFlaggedDialog } from './ReviewFlaggedDialog';

export interface CatalogFormTexts {
  deactivate: string;
  reactivate: string;
  deactivateTitle: (name: string) => string;
  deactivateText: string;
  deactivateImpact: (count: number) => string;
  flaggedTitle: string;
}

export interface CatalogFormScreenProps<TValues extends FormValues> {
  mode: 'create' | 'edit';
  model: CatalogFormModel<CatalogItem, TValues>;
  name: string;
  texts: CatalogFormTexts;
  offline: boolean;
  children: ReactNode;
  onViewFlagged: () => void;
  allowDeactivation?: boolean;
}

export function CatalogFormScreen<TValues extends FormValues>({
  mode,
  model,
  name,
  texts,
  offline,
  children,
  onViewFlagged,
  allowDeactivation = true,
}: CatalogFormScreenProps<TValues>) {
  const { base, dialog } = model;
  const editing = mode === 'edit' && base !== null && allowDeactivation;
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
        {model.banner ? (
          <Banner kind="error" text={model.banner.text} action={model.banner.action} />
        ) : null}

        {children}

        {editing ? (
          <>
            <SwitchRow
              testID="catalog-active"
              label={t.catalog.activeLabel}
              value={model.active}
              onValueChange={model.setActive}
              disabled={writeDisabled}
            />
            {base.isActive ? (
              <Button
                variant="destructiveText"
                label={texts.deactivate}
                onPress={model.deactivate}
                disabled={writeDisabled}
              />
            ) : (
              <Button
                variant="tertiary"
                label={texts.reactivate}
                onPress={model.reactivate}
                disabled={writeDisabled}
              />
            )}
          </>
        ) : null}
      </KeyboardAwareScrollView>

      <KeyboardStickyView style={styles.footer} offset={footer.offset} onLayout={footer.onLayout}>
        <Button
          testID="catalog-save"
          label={t.catalog.save}
          onPress={model.submit}
          loading={model.saving && !dialog}
          disabled={offline}
          accessibilityHint={offline ? t.offline.writeDisabled : undefined}
        />
      </KeyboardStickyView>

      {dialog?.type === 'deactivate' ? (
        <Dialog
          visible
          title={texts.deactivateTitle(name)}
          text={texts.deactivateText}
          confirmLabel={t.catalog.deactivateConfirm}
          cancelLabel={t.catalog.back}
          confirmVariant="destructive"
          confirmLoading={model.saving || (dialog.impact === null && !dialog.impactFailed)}
          onConfirm={model.confirmDeactivation}
          onCancel={model.closeDialog}
        >
          <ImpactLine
            impact={dialog.impact}
            failed={dialog.impactFailed}
            text={texts.deactivateImpact}
          />
        </Dialog>
      ) : null}

      {dialog?.type === 'flagged' ? (
        <ReviewFlaggedDialog
          title={texts.flaggedTitle}
          count={dialog.count}
          onView={() => {
            model.closeDialog();
            onViewFlagged();
          }}
          onClose={model.closeDialog}
        />
      ) : null}
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: theme.color.bg.canvas },
  content: { padding: theme.space[4], gap: theme.space[4] },
  footer: {
    paddingVertical: theme.space[3],
    paddingHorizontal: theme.space[4],
    backgroundColor: theme.color.bg.surface,
    borderTopWidth: 1,
    borderTopColor: theme.color.border.subtle,
  },
});
